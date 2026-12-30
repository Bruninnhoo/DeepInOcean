"""Plays the multiplayer test by itself: two game windows, with lag between them.

    python tools/autotest.py [one-way delay in ms, default 75] [jitter in ms, default 25]

The host window steers; the guest joins through a proxy that delays every packet. Results are the [AUTOTEST] lines.
"""
import asyncio, pathlib, random, re, subprocess, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
DELAY = float(sys.argv[1]) if len(sys.argv) > 1 else 75
JITTER = float(sys.argv[2]) if len(sys.argv) > 2 else 25
LISTEN, HOST = 25599, 25598   # same ports as AutoTestWorld
OPTIONS = ("onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\nrenderDistance:8\nmaxFps:60\n"
           "soundCategory_master:0.0\ntutorialStep:none\nnarrator:0\n")


async def pump(reader, writer):
    """Forwards bytes in order, each chunk late by DELAY +- JITTER."""
    loop, queue, last = asyncio.get_running_loop(), asyncio.Queue(), 0.0

    async def send():
        while True:
            when, data = await queue.get()
            await asyncio.sleep(max(0, when - loop.time()))
            if not data:
                writer.close()
                return
            writer.write(data)
            await writer.drain()

    sender = asyncio.create_task(send())
    try:
        while True:
            data = await reader.read(65536)
            last = max(last, loop.time() + (DELAY + random.uniform(-JITTER, JITTER)) / 1000)
            queue.put_nowait((last, data))
            if not data:
                break
    except OSError:
        queue.put_nowait((0, b""))
    try:
        await sender
    except OSError:
        pass


async def accept(reader, writer):
    try:
        up_reader, up_writer = await asyncio.open_connection("127.0.0.1", HOST)
    except OSError:
        writer.close()
        return
    await asyncio.gather(pump(reader, up_writer), pump(up_reader, writer))


async def main():
    for name in ("host", "guest"):
        folder = ROOT / f"run-autotest-{name}"
        folder.mkdir(exist_ok=True)
        (folder / "options.txt").write_text(OPTIONS)
    await asyncio.start_server(accept, "127.0.0.1", LISTEN)
    game = await asyncio.create_subprocess_exec(str(ROOT / "gradlew.bat"), "--console=plain", "--continue", "runAutotestHost", "runAutotestGuest",
                                                cwd=ROOT, stdout=asyncio.subprocess.PIPE, stderr=subprocess.STDOUT)
    async def output():
        async for raw in game.stdout:
            line = raw.decode("utf-8", "replace").rstrip()
            if re.search(r"AUTOTEST\]|moved wrongly|moved too quickly|Exception|Caused by|error:|BUILD|lost connection|FAILED", line):
                print(line, flush=True)
    try:
        await asyncio.wait_for(output(), 240)
    except asyncio.TimeoutError:
        print("TIMEOUT: stopping the test games")
        subprocess.run(["taskkill", "/T", "/F", "/PID", str(game.pid)], capture_output=True)


asyncio.run(main())
