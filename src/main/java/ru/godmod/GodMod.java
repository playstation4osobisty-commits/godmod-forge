package ru.godmod;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

@Mod(GodMod.MODID)
public class GodMod {
    public static final String MODID = "godmod";
    public static final Logger LOGGER = LogUtils.getLogger();
    public GodMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, GodConfig.SPEC);
        GodEntities.register();
        MinecraftForge.EVENT_BUS.register(GodChatHandler.class);
    }
}
