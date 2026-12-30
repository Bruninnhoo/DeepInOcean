package dev.brunodev.ships;

import dev.brunodev.ships.world.Port;
import dev.brunodev.ships.world.SeaGenerator;
import net.minecraft.commands.arguments.IntegerArgument;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /navio teste | consertar | porto | criar | remover | mar <0-10> | onda | peixe | afogado | coisa | grande | intruso <baiacu, enguia, polvo> | nevoeiro | caranguejos | carga | porta | pescador | mergulhador | fogo [motor, eletrica, porao, aqui] | gaivota | molhar | enjoo | prazo <minutos> | dinheiro <quanto> | quebrar <motor, eletrica, filtro, cano> */
final class ShipCommand {
    private ShipCommand() {}

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("navio").requires(Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
            .then(Commands.literal("criar").executes(c -> create(c.getSource())))
            .then(Commands.literal("porto").executes(c -> port(c.getSource())).then(Commands.literal("reformar").executes(c -> rebuildPort(c.getSource()))))
            .then(Commands.literal("remover").executes(c -> nearest(c.getSource(), "Navio removido.", ShipEntity::discard)))
            .then(Commands.literal("onda").executes(c -> nearest(c.getSource(), "Lá vem a onda!", ShipEntity::callWave)))
            .then(Commands.literal("peixe").executes(c -> nearest(c.getSource(), "Peixe fresco no cercado!", ship -> ship.cooler().pour(c.getSource().getLevel(), ship, 40, true))))
            .then(Commands.literal("ancora").executes(c -> nearest(c.getSource(), "Âncora: solta ou recolhida na hora.", ship -> {
                if (ship.anchor().status().chain() > 0) ship.anchor().renew();
                else ship.anchor().click(c.getSource().getLevel(), ship, null);
            })))
            .then(Commands.literal("intruso")
                .then(Commands.literal("baiacu").executes(c -> stowaway(c.getSource(), Intruso.PUFFER)))
                .then(Commands.literal("enguia").executes(c -> stowaway(c.getSource(), Intruso.EEL)))
                .then(Commands.literal("polvo").executes(c -> stowaway(c.getSource(), Intruso.OCTOPUS))))
            .then(Commands.literal("nevoeiro").executes(c -> nearest(c.getSource(), null, ship -> {
                boolean on = !ship.nevoeiro().isHere();
                if (on) ship.nevoeiro().begin(c.getSource().getLevel(), ship);
                else ship.nevoeiro().end();
                c.getSource().sendSuccess(() -> Component.literal(on ? "O nevoeiro está chegando. As pedras sobem a uns 60 blocos do navio, e nunca a menos de 200 do cais. De novo o comando: ele vai embora." : "O nevoeiro está indo embora."), false);
            })))
            .then(fire("fogo", null).then(fire("motor", new Vec3(2.2, 1, -13))).then(fire("eletrica", new Vec3(0, 3.5, -7))).then(fire("porao", new Vec3(0, 1, 5))).then(Commands.literal("aqui").executes(c -> {
                Vec3 at = c.getSource().getPosition().add(Vec3.directionFromRotation(0, c.getSource().getRotation().y).scale(1.8));
                return nearest(c.getSource(), "Fogo!", ship -> ship.fogo().start(c.getSource().getLevel(), ship, ship.pose().toLocal(at)));
            })))
            .then(Commands.literal("carga").executes(c -> nearest(c.getSource(), "Tudo solto! Com /navio onda a carga corre de um lado para o outro.", ship -> {
                if (ship.carga().aboard() == 0) ship.carga().stock();
                ship.carga().loosen(c.getSource().getLevel(), ship, -1);
            }))
                .then(Commands.literal("achado").executes(c -> nearest(c.getSource(), "Veio mais uma coisa na rede.", ship -> ship.carga().bring(c.getSource().getLevel(), ship, ship.far())))))
            .then(Commands.literal("caranguejos").executes(c -> nearest(c.getSource(), "Tem alguma coisa arranhando o casco...", ship -> {
                if (ship.cooler().status().onDeck() == 0) ship.cooler().pour(c.getSource().getLevel(), ship, 20, false);
                ship.caranguejos().come(c.getSource().getLevel(), ship, 4);
            })))
            .then(Commands.literal("carranca").executes(c -> nearest(c.getSource(), "Tem algo na rede. Suba e abra (ela só anda à noite).", ship -> ship.carranca().bite())))
            .then(Commands.literal("afogado").executes(c -> summon(c.getSource(), Haunting.DROWNED, "Alguém está subindo pela borda, onde ninguém olha. Contem quantos vocês são.")))
            .then(Commands.literal("coisa").executes(c -> summon(c.getSource(), Haunting.CELLAR, null)))
            .then(Commands.literal("grande").executes(c -> summon(c.getSource(), Haunting.HUGE, "Algo grande está vindo. De olho na água.")))
            .then(Commands.literal("olho").executes(c -> nearest(c.getSource(), "Algo está abrindo na água, na frente do navio. Não olhe por muito tempo.", ship -> ship.haunting().olho().open(Math.PI / 2 - 0.9))))
            .then(Commands.literal("sanidade").then(Commands.argument("quanto", IntegerArgument.integer(0, 100)).executes(c -> {
                ServerPlayer player = c.getSource().getPlayerOrException();
                int mind = IntegerArgument.getInteger(c, "quanto");
                return nearest(c.getSource(), "Sua sanidade agora é " + mind + " de 100. Abaixo de 70 vêm os sons, de 45 as aparições, de 20 o pior.", ship -> ship.haunting().sanity().set(player, mind));
            })))
            .then(Commands.literal("mergulhador").executes(c -> summon(c.getSource(), Haunting.DIVER, "Ele está subindo pelo casco. A ponta da mangueira arrasta atrás dele; a válvula de ar fica na casa de máquinas, ao lado da garrafa amarela.")))
            .then(Commands.literal("pescador").executes(c -> nearest(c.getSource(), null, ship -> {
                boolean came = ship.haunting().pescador().cast(c.getSource().getLevel(), ship);
                c.getSource().sendSuccess(() -> Component.literal(came ? "Um peixe caiu no convés, na frente do cercado. Não é peixe seu: procure a linha." : "Ele não tem como pescar aqui: precisa de uns 8 blocos de água embaixo do navio."), false);
            })))
            .then(Commands.literal("porta").executes(c -> {
                ServerPlayer player = c.getSource().getPlayerOrException();
                return nearest(c.getSource(), null, ship -> {
                    if (ship.haunting().sanity().of(player) > 35) ship.haunting().sanity().set(player, 35);
                    boolean came = ship.haunting().imitador().come(c.getSource().getLevel(), ship, player, false);
                    c.getSource().sendSuccess(() -> Component.literal(came ? "Tem uma porta a mais neste andar, e só você vê (sua sanidade está em 35 ou menos). Cuidado com qual você abre." : "Não há parede para ela aqui. Tente nos corredores da casa, das cabines ou lá embaixo."), false);
                });
            }))
            .then(Commands.literal("tubarao").executes(c -> nearest(c.getSource(), "Um tubarão espera por quem cair na água. Use também /navio homemaomar.", ship -> ship.shark().summon())))
            .then(Commands.literal("homemaomar").executes(c -> {
                ServerPlayer player = c.getSource().getPlayerOrException();
                return nearest(c.getSource(), "Homem ao mar! A boreste, a 14 blocos do casco.", ship -> {
                    ship.unseat(player);
                    Vec3 at = ship.pose().toWorld(new Vec3(-20, ShipShape.DRAFT - 1, -1.3));
                    player.teleportTo(at.x, at.y, at.z);
                });
            }))
            .then(Commands.literal("teste").executes(c -> nearest(c.getSource(), null, ship -> {
                boolean on = !ship.trouble().isPeaceful();
                ship.trouble().setPeaceful(on);
                if (on) ship.repairAll();
                c.getSource().sendSuccess(() -> Component.literal(on ? "Modo de teste LIGADO: tudo consertado, nada quebra sozinho e o prazo parou. Só acontece o que você pedir por comando." : "Modo de teste DESLIGADO: o mar volta a dar trabalho."), false);
            })))
            .then(Commands.literal("consertar").executes(c -> nearest(c.getSource(), "Tudo consertado.", ShipEntity::repairAll)))
            .then(Commands.literal("gaivota").executes(c -> nearest(c.getSource(), "Olha a gaivota! Fique perto do cercado...", ship -> ship.gull().come(c.getSource().getLevel(), ship))))
            .then(Commands.literal("molhar").executes(c -> nearest(c.getSource(), "Convés molhado: não corra!", ship -> ship.slick().soak(c.getSource().getLevel().getRandom(), ship.sea()))))
            .then(Commands.literal("enjoo").executes(c -> {
                c.getSource().getPlayerOrException().addEffect(new MobEffectInstance(MobEffects.NAUSEA, 800));
                return 1;
            }))
            .then(Commands.literal("prazo").then(Commands.argument("minutos", IntegerArgument.integer(0, 1000)).executes(c -> {
                int minutes = IntegerArgument.getInteger(c, "minutos");
                return nearest(c.getSource(), "Prazo: " + minutes + " min", ship -> ship.contract().setLeft(minutes * 1200 + 1));
            })))
            .then(Commands.literal("dinheiro").then(Commands.argument("quanto", IntegerArgument.integer(0, 100000)).executes(c -> {
                int money = IntegerArgument.getInteger(c, "quanto");
                return nearest(c.getSource(), "Dinheiro: $" + money, ship -> ship.contract().setMoney(money));
            })))
            .then(Commands.literal("quebrar")
                .then(Commands.literal("motor").executes(c -> breakDown(c.getSource(), Machinery.ENGINES, 2)))
                .then(Commands.literal("eletrica").executes(c -> breakDown(c.getSource(), Machinery.ELECTRICITY, 1)))
                .then(Commands.literal("filtro").executes(c -> breakDown(c.getSource(), Machinery.FILTERS, 4)))
                .then(Commands.literal("freezer").executes(c -> nearest(c.getSource(), "O freezer travou de gelo!", ship -> ship.cooler().freeze(c.getSource().getLevel(), ship))))
                .then(Commands.literal("cano").executes(c -> nearest(c.getSource(), "Um cano estourou!", ship -> ship.leaks().burstAny(c.getSource().getLevel(), ship)))))
            .then(Commands.literal("mare")
                .then(Commands.literal("proa").executes(c -> tide(c.getSource(), new Vec3(0, 0, -1))))
                .then(Commands.literal("popa").executes(c -> tide(c.getSource(), new Vec3(0, 0, 1))))
                .then(Commands.literal("bombordo").executes(c -> tide(c.getSource(), new Vec3(-1, 0, 0))))
                .then(Commands.literal("boreste").executes(c -> tide(c.getSource(), new Vec3(1, 0, 0)))))
            .then(Commands.literal("mar").then(Commands.argument("forca", IntegerArgument.integer(0, 10)).executes(c -> {
                int sea = IntegerArgument.getInteger(c, "forca");
                return nearest(c.getSource(), "Força da maré: " + sea + ", até ela virar", ship -> ship.setSea(sea / 10f));
            }))));
    }

    private static int create(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (SeaGenerator.map(level) != null) {
            // Ships of this sea come from the port
            level.getChunk(Port.BERTH);
            if (Ships.in(level).stream().anyMatch(s -> s.distanceToSqr(Vec3.atCenterOf(Port.BERTH)) < 70 * 70)) {
                source.sendFailure(Component.literal("Já há um navio no porto."));
                return 0;
            }
            level.addFreshEntity(Port.ship(level, Port.BERTH));
            source.sendSuccess(() -> Component.literal("Navio novo no cais do porto."), false);
            return 1;
        }
        Vec3 at = source.getPosition();
        float yaw = source.getRotation().y;
        double a = Math.toRadians(yaw);
        ShipEntity ship = new ShipEntity(ShipsMod.SHIP.get(), source.getLevel());
        // Ahead of whoever asked, side on, so a ladder is right there; farther out if it would touch land
        boolean afloat = false;
        for (double d = 17; d <= 110 && !afloat; d += 3) {
            afloat = ship.launch(source.getLevel(), new ShipPose(at.x - Math.sin(a) * d, at.y, at.z + Math.cos(a) * d, yaw + 90));
        }
        if (!afloat) {
            source.sendFailure(Component.literal("Não cabe aqui: o navio tem " + Math.round(ShipModel.BOW - ShipModel.STERN) + " blocos de comprimento. Olhe para o mar aberto e tente de novo."));
            return 0;
        }
        ship.trouble().setPeaceful(true);
        source.getLevel().addFreshEntity(ship);
        source.sendSuccess(() -> Component.literal("Navio criado à sua frente, sem porto nem cota (use /navio porto para isso). Suba pela escada amarela no casco. O leme fica na ponte, no último andar; a casa de máquinas, embaixo do refeitório. Nada quebra sozinho neste navio: /navio teste liga e desliga isso."), false);
        return 1;
    }

    /** To the old port: in this world if it is made of our sea, or else in the sea next to it. */
    private static int port(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = SeaGenerator.map(source.getLevel()) != null ? source.getLevel() : SeaGenerator.map(source.getServer().overworld()) != null ? source.getServer().overworld() : source.getServer().getLevel(SeaGenerator.DIMENSION);
        if (level == null) {
            source.sendFailure(Component.literal("Este mundo não tem o mar do porto. Crie um mundo do tipo Mar Aberto."));
            return 0;
        }
        Vec3 quay = new Quay(Port.BERTH, Port.OUT).middle();
        level.getChunk(BlockPos.containing(quay));
        player.teleportTo(level, quay.x, quay.y, quay.z, java.util.Set.of(), Port.OUT.toYRot(), 0, true);
        source.sendSuccess(() -> Component.literal("Porto velho. Pesquem " + Contract.FIRST + " kg e tragam para a balança em " + Contract.TIME / 1200 + " minutos. A loja é do Seu Anchova."), false);
        return 1;
    }

    /** The new port in place of the old one, for worlds that already have one. */
    private static int rebuildPort(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        var sea = SeaGenerator.map(level);
        if (sea == null) {
            source.sendFailure(Component.literal("Vá ao porto primeiro: /navio porto."));
            return 0;
        }
        Port.rebuild(level, sea);
        source.sendSuccess(() -> Component.literal("Porto reformado. O que estava guardado em barris ficou no lugar."), false);
        return 1;
    }

    private static int tide(CommandSourceStack source, Vec3 way) {
        return nearest(source, "A maré está virando.", ship -> {
            Vec3 to = ship.pose().rotate(way);
            ship.tides().turn((float) Math.toDegrees(Math.atan2(to.z, to.x)));
        });
    }

    /** In the pen, under fresh fish. */
    private static int stowaway(CommandSourceStack source, int kind) {
        return nearest(source, null, ship -> {
            ship.cooler().pour(source.getLevel(), ship, 25, false);
            ship.intruso().hide(source.getLevel(), ship, kind);
        });
    }

    /** Makes it come from that side of the nearest ship. */
    private static int summon(CommandSourceStack source, int kind, @org.jspecify.annotations.Nullable String message) {
        return nearest(source, message, ship -> ship.haunting().summon(source.getLevel(), ship, kind));
    }

    /** Without a place: in the galley. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> fire(String name, @org.jspecify.annotations.Nullable Vec3 at) {
        return Commands.literal(name).executes(c -> nearest(c.getSource(), "Pegou fogo! Extintores: ponte e corredor das máquinas. O esfregão também apaga, devagar. Porta fechada segura o fogo; na fumaça, agache-se.",
            ship -> ship.fogo().start(c.getSource().getLevel(), ship, at == null ? new Vec3(-2.9, 6, -14.9) : at)));
    }

    private static int breakDown(CommandSourceStack source, int first, int count) {
        return nearest(source, "Quebrou!", ship -> ship.machinery().breakDown(source.getLevel(), ship, first + source.getLevel().getRandom().nextInt(count)));
    }

    private static int nearest(CommandSourceStack source, @org.jspecify.annotations.Nullable String message, Consumer<ShipEntity> action) {
        ShipEntity best = null;
        for (ShipEntity ship : Ships.in(source.getLevel())) {
            if (best == null || ship.distanceToSqr(source.getPosition()) < best.distanceToSqr(source.getPosition())) best = ship;
        }
        if (best == null) {
            source.sendFailure(Component.literal("Nenhum navio por perto."));
            return 0;
        }
        action.accept(best);
        if (message != null) source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }
}
