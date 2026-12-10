package de.nacedev.zombieapokalypse.core;

import de.nacedev.zombieapokalypse.ZombieApokalypse;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Haengt jedem schlauen Zombie sein "Gehirn" an. Das Gehirn wird mit dem Zombie gespeichert
 * (Inventar, Rolle, Ziel ...) und beim Wechsel durch ein Portal mitgenommen.
 */
public final class BrainCapability {
    private BrainCapability() {}

    public static final Capability<ZombieBrain> BRAIN = CapabilityManager.get(new CapabilityToken<>() {});
    public static final ResourceLocation ID = ZombieApokalypse.id("brain");

    public static void register(RegisterCapabilitiesEvent event) {
        event.register(ZombieBrain.class);
    }

    @Mod.EventBusSubscriber(modid = ZombieApokalypse.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Attach {
        private Attach() {}

        @SubscribeEvent
        public static void attach(AttachCapabilitiesEvent<Entity> event) {
            Entity e = event.getObject();
            if (e instanceof Zombie zombie && SmartZombies.isSmartType(zombie)) {
                if (e.level() != null && e.level().isClientSide) return;
                event.addCapability(ID, new Provider(zombie));
            }
        }
    }

    public static final class Provider implements ICapabilitySerializable<CompoundTag> {
        private final ZombieBrain brain;
        private final LazyOptional<ZombieBrain> optional;

        Provider(Zombie zombie) {
            this.brain = new ZombieBrain(zombie);
            this.optional = LazyOptional.of(() -> brain);
        }

        @NotNull
        @Override
        public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
            return cap == BRAIN ? optional.cast() : LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            return brain.save();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            brain.load(nbt);
        }
    }
}
