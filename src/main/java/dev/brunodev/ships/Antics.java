package dev.brunodev.ships;

import net.minecraft.network.RegistryFriendlyByteBuf;

/** What clients know of the smaller troubles aboard: wet floors, the pan, the toilet, the gull, what is left of the spares, the anchor, and who hangs from it by the foot, what keeps the fish, what came up at night, the lifebuoys, what the night brought, who is after swimmers, what does not belong among the fish, the fog, the crabs, the freight, the fire, which doors are shut, and which are on their way. */
public record Antics(Slick.Status slick, Galley.Status galley, Toilet.Status toilet, Gull.Status gull, Contract.Status contract, Anchor.Status anchor, Snare.Status snare, Cooler.Status cooler, Carranca.Status carranca, Lifebuoy.Status lifebuoy, Haunting.Status haunting, Shark.Status shark, Intruso.Status intruso, Nevoeiro.Status nevoeiro, Caranguejos.Status caranguejos, Carga.Status carga, Fogo.Status fogo, int doors, java.util.List<Doors.Move> swinging) {
    public static final Antics NONE = new Antics(Slick.Status.CLEAN, Galley.Status.EMPTY, Toilet.Status.QUIET, Gull.Status.AWAY, Contract.Status.NONE, Anchor.Status.UP, Snare.Status.NONE, Cooler.Status.NEW, Carranca.Status.NONE, Lifebuoy.Status.NONE, Haunting.Status.NONE, Shark.Status.NONE, Intruso.Status.NONE, Nevoeiro.Status.CLEAR, Caranguejos.Status.NONE, Carga.Status.NONE, Fogo.Status.NONE, 0, java.util.List.of());

    public void write(RegistryFriendlyByteBuf buf) {
        slick.write(buf);
        galley.write(buf);
        toilet.write(buf);
        gull.write(buf);
        contract.write(buf);
        anchor.write(buf);
        snare.write(buf);
        cooler.write(buf);
        carranca.write(buf);
        lifebuoy.write(buf);
        haunting.write(buf);
        shark.write(buf);
        intruso.write(buf);
        nevoeiro.write(buf);
        caranguejos.write(buf);
        carga.write(buf);
        fogo.write(buf);
        buf.writeInt(doors);
        Doors.Move.write(buf, swinging);
    }

    public static Antics read(RegistryFriendlyByteBuf buf) {
        return new Antics(Slick.Status.read(buf), Galley.Status.read(buf), Toilet.Status.read(buf), Gull.Status.read(buf), Contract.Status.read(buf), Anchor.Status.read(buf), Snare.Status.read(buf), Cooler.Status.read(buf), Carranca.Status.read(buf), Lifebuoy.Status.read(buf), Haunting.Status.read(buf), Shark.Status.read(buf), Intruso.Status.read(buf), Nevoeiro.Status.read(buf), Caranguejos.Status.read(buf), Carga.Status.read(buf), Fogo.Status.read(buf), buf.readInt(), Doors.Move.read(buf));
    }
}
