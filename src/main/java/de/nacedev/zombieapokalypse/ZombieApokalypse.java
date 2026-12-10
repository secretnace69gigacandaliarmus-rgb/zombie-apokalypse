package de.nacedev.zombieapokalypse;

import com.mojang.logging.LogUtils;
import de.nacedev.zombieapokalypse.core.BrainCapability;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Zombie Apokalypse – macht alle Zombies (Zombie, Wuestenzombie, Zombiedorfbewohner) richtig schlau.
 * Die komplette KI laeuft auf dem Server; der Client braucht nur die Sprachdateien.
 */
@Mod(ZombieApokalypse.MODID)
public class ZombieApokalypse {
    public static final String MODID = "zombieapokalypse";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ZombieApokalypse() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(BrainCapability::register);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
