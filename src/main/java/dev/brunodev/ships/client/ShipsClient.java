package dev.brunodev.ships.client;

import com.google.common.reflect.TypeToken;
import dev.brunodev.ships.Sea;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.dev.AutoTestClient;
import dev.brunodev.ships.net.ShipSync;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = ShipsMod.MODID, dist = Dist.CLIENT)
public class ShipsClient {
    private static final DependentDeferredRegister.EntityRenderers RENDERERS = DependentDeferredRegister.createEntityRenderers(ShipsMod.MODID);

    private static final DependentDeferredRegister.ParticleProviders PARTICLES = DependentDeferredRegister.createParticleProviders(ShipsMod.MODID);

    static {
        RENDERERS.registerRenderer(ShipsMod.SHIP, ShipRenderer::new);
        RENDERERS.registerRenderer(ShipsMod.SHOPKEEPER, ShopkeeperRenderer::new);
        PARTICLES.<SimpleParticleType>registerSpriteRegistration(ShipsMod.SPRAY, sprites -> (type, level, x, y, z, xd, yd, zd, random) -> new SprayParticle(level, x, y, z, xd, yd, zd, sprites.get(random)));
        PARTICLES.<SimpleParticleType>registerSpriteRegistration(ShipsMod.FOAM, sprites -> (type, level, x, y, z, size, yd, zd, random) -> new FoamParticle(level, x, y, z, size, sprites));
    }

    public ShipsClient(IEventBus modBus) {
        RENDERERS.register(modBus);
        PARTICLES.register(modBus);
        modBus.addListener(ShipsClient::registerPayloadHandlers);
        modBus.addListener(ShipsClient::registerRenderModifiers);
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) -> {
            for (var skin : event.getSkins()) {
                net.minecraft.client.renderer.entity.player.AvatarRenderer<net.minecraft.client.player.AbstractClientPlayer> renderer = event.getPlayerRenderer(skin);
                if (renderer != null) renderer.addLayer(new FacelessLayer(renderer));
            }
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterHudLayersEvent event) -> {
            event.registerBelowAll(ShipsMod.id("dread"), Visions::draw);
            event.registerAboveAll(ShipsMod.id("lookout"), Mist::draw);
            event.registerAboveAll(ShipsMod.id("swimming"), Swimming::draw);
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) -> {
            event.register(Torches.KEY);
        });
        NeoForge.EVENT_BUS.addListener(ClientDeck::beforeEntityTick);
        NeoForge.EVENT_BUS.addListener(ClientDeck::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ClientDeck::onFrame);
        NeoForge.EVENT_BUS.addListener(HelmControls::onInteract);
        NeoForge.EVENT_BUS.addListener(HelmControls::onMovementInput);
        NeoForge.EVENT_BUS.addListener(HelmControls::onClientTick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> {
            Torches.tick();
            Visions.tick();
            Mist.tick();
            Smoke.tick();
        });
        NeoForge.EVENT_BUS.addListener(Night::onFogColor);
        NeoForge.EVENT_BUS.addListener(Night::onFog);
        // After the night, whatever that made of it
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, Smoke::onFogColor);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, Smoke::onFog);
        Sea.drawnBy(ClientSea::now);
        AutoTestClient.init();
    }

    private static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(dev.brunodev.ships.net.OpenShop.TYPE, (shop, context) -> ShopScreen.show(shop));
        event.register(dev.brunodev.ships.net.OpenChart.TYPE, (chart, context) -> ChartScreen.show(chart));
        event.register(dev.brunodev.ships.net.Mind.TYPE, (mind, context) -> Visions.receive(mind));
        event.register(ShipSync.TYPE, (sync, context) -> {
            if (context.player().level().getEntity(sync.ship()) instanceof ShipEntity ship) ship.receive(sync);
        });
    }

    private static void registerRenderModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {}, ClientDeck::tiltWithShip);
    }
}
