package ru.godmod;

import net.minecraftforge.common.ForgeConfigSpec;

public final class GodConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.ConfigValue<String> API_KEY;
    public static final ForgeConfigSpec.ConfigValue<String> MODEL;
    public static final ForgeConfigSpec.BooleanValue ALLOW_EVERYONE;
    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("god_ai");
        API_KEY = b.comment("OpenAI API key. Keep it private.").define("apiKey", "");
        MODEL = b.comment("Chat model name.").define("model", "gpt-4o-mini");
        b.pop();
        ALLOW_EVERYONE = b.comment("Let non-operators use game orders (give, commands, teleport). Dangerous on public servers.")
                .define("allowEveryone", false);
        SPEC = b.build();
    }
    private GodConfig() {}
}
