package com.testmod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.monster.zombie.Zombie;

import java.util.*;

public class TestMod implements ModInitializer {
    static final Map<UUID, Fighter> FIGHTERS = new HashMap<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> {
            // Vanilla already has /test (ops only); these subcommands are merged into it.
            var root = Commands.literal("test");
            for (Style style : Style.values()) {
                root.then(Commands.literal(style.name().toLowerCase(Locale.ROOT))
                        .executes(ctx -> spawn(ctx.getSource(), style)));
            }
            root.then(Commands.literal("clear").executes(ctx -> {
                int count = FIGHTERS.size();
                FIGHTERS.values().forEach(Fighter::remove);
                FIGHTERS.clear();
                ctx.getSource().sendSuccess(() -> Component.literal("Removed " + count + " fighter(s)"), false);
                return count;
            }));
            dispatcher.register(root);
        });

        // Re-adopt fighters after a world reload.
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!(entity instanceof Zombie zombie)) return;
            for (Style style : Style.values()) {
                if (zombie.entityTags().contains(style.tag())) {
                    FIGHTERS.put(zombie.getUUID(), new Fighter(zombie, style));
                }
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (Fighter fighter : new ArrayList<>(FIGHTERS.values())) {
                if (fighter.isGone()) {
                    fighter.cleanup();
                    FIGHTERS.remove(fighter.id());
                } else {
                    fighter.tick();
                }
            }
        });
    }

    private static int spawn(CommandSourceStack source, Style style) {
        Zombie zombie = Fighter.spawn(source.getLevel(), source.getPosition(), source.getRotation().y, style);
        if (zombie == null) {
            source.sendFailure(Component.literal("Could not spawn the zombie"));
            return 0;
        }
        FIGHTERS.put(zombie.getUUID(), new Fighter(zombie, style));
        source.sendSuccess(() -> Component.literal("Spawned " + style.name().toLowerCase(Locale.ROOT)
                + " zombie. Be in survival on a non-peaceful difficulty."), false);
        return 1;
    }
}
