package ru.godmod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

public final class GodChatHandler {
    private static final String PREFIX = "(бог)";
    private static final int MAX_MOBS = 50;
    private static final Pattern COUNT = Pattern.compile("(?<![\\w:.-])(\\d{1,9})(?![\\w:.])");
    private static final Pattern COORDS = Pattern.compile("(-?\\d+)\\s+(-?\\d+)\\s+(-?\\d+)");
    private static final Set<UUID> WAITING_FOR_AI = ConcurrentHashMap.newKeySet();
    private GodChatHandler() {}

    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        String raw = event.getMessage().getString().trim();
        if (!raw.toLowerCase(Locale.ROOT).startsWith(PREFIX)) return;
        event.setCanceled(true);

        ServerPlayer player = event.getPlayer();
        String request = raw.substring(PREFIX.length()).trim();
        // World changes must run on the server thread
        player.getServer().execute(() -> handle(player, request));
    }

    private static void handle(ServerPlayer player, String request) {
        if (request.isEmpty()) {
            tell(player, "Напиши запрос после (бог). Пример: (бог) дай 64 алмаза");
            return;
        }
        try {
            if (!runOrder(player, request)) askAi(player, request);
        } catch (Exception ex) {
            GodMod.LOGGER.error("Order failed: {}", request, ex);
            tell(player, "Не удалось выполнить запрос: " + ex.getMessage());
        }
    }

    private static void askAi(ServerPlayer player, String request) {
        UUID id = player.getUUID();
        if (!WAITING_FOR_AI.add(id)) {
            tell(player, "Подожди, я ещё отвечаю на прошлый вопрос.");
            return;
        }
        MinecraftServer server = player.getServer();
        tell(player, "Думаю над ответом...");
        try {
            GodAi.ask(player.getGameProfile().getName(), request).whenComplete((answer, error) ->
                    server.execute(() -> {
                        WAITING_FOR_AI.remove(id);
                        ServerPlayer current = server.getPlayerList().getPlayer(id);
                        if (current != null) tell(current, error == null ? answer : "Ошибка ИИ.");
                    }));
        } catch (RuntimeException ex) {
            WAITING_FOR_AI.remove(id);
            throw ex;
        }
    }

    private static boolean allowed(ServerPlayer player) {
        return GodConfig.ALLOW_EVERYONE.get() || player.hasPermissions(2)
                || player.getServer().isSingleplayerOwner(player.getGameProfile());
    }

    /** Returns false if the text is not a game order. */
    private static boolean runOrder(ServerPlayer player, String input) {
        String l = input.toLowerCase(Locale.ROOT).replace('ё', 'е');
        String[] w = l.split("[^\\p{L}\\p{N}_:]+");

        String command = input.startsWith("/") ? input.substring(1) : input;
        String first = command.split("\\s+", 2)[0];
        boolean vanilla = player.getServer().getCommands().getDispatcher().getRoot().getChild(first) != null;

        if (!vanilla && (input.endsWith("?") || is(w.length > 0 ? new String[]{w[0]} : w,
                "как", "почему", "зачем", "что", "кто", "где", "когда", "сколько", "расскажи", "объясни",
                "какой", "какая", "какие"))) return false;

        Runnable action = vanilla ? () -> run(player, command) : parse(player, l, w);
        if (action == null) return false;
        if (!allowed(player)) tell(player, "Игровые приказы доступны только операторам сервера.");
        else action.run();
        return true;
    }

    private static Runnable parse(ServerPlayer player, String l, String[] w) {
        boolean spawn = is(w, "заспавни", "спавни", "призови", "создай", "spawn");

        if (has(l, "убери бога", "прогони бога", "бог исчезни", "исчезни")) return () -> removeGods(player);
        if ((spawn && is(w, "бога", "бог")) || has(l, "появись", "приди ко мне"))
            return () -> run(player, "summon godmod:god ~ ~ ~");
        if (has(l, "убей всех", "убить всех"))
            return () -> killMobs(player, has(l, "монстр", "враг", "враждебн"));

        // "дай опыт" or "создай ночь" are not items or mobs, so unknown names fall through to the other orders
        boolean give = is(w, "дай", "дайте", "выдай", "выдайте", "подари", "получи", "give");
        if (give) {
            String id = itemId(l, w);
            if (id != null) return () -> give(player, id, number(l, 1));
        }
        if (spawn) {
            String id = mobId(l, w);
            if (id != null) return () -> summon(player, id, number(l, 1));
        }

        if (is(w, "телепортируй", "телепорт", "перенеси", "отправь", "найди", "отыщи", "тп")) {
            GodStructures.Target target = GodStructures.find(l, w);
            if (target != null) return () -> GodStructures.teleport(player, target);
            Matcher c = COORDS.matcher(l);
            if (c.find()) return () -> run(player, "tp @s " + c.group(1) + " " + c.group(2) + " " + c.group(3));
            return null;
        }

        String c = null;
        if (has(l, "исцели", "вылечи", "полное здоровье")) c = "effect give @s minecraft:instant_health 1 10 true";
        else if (has(l, "накорми", "голод", "сытость")) c = "effect give @s minecraft:saturation 10 10 true";
        else if (has(l, "бессмерт", "неуязвим")) c = "effect give @s minecraft:resistance 999999 4 true";
        else if (has(l, "убери дождь", "убери грозу", "останови дождь", "солнечн") || is(w, "ясно", "ясную")) c = "weather clear";
        else if (is(w, "гроза", "грозу", "молния", "молнии")) c = "weather thunder";
        else if (is(w, "дождь")) c = "weather rain";
        else if (is(w, "ночь")) c = "time set night";
        else if (is(w, "утро")) c = "time set 0";
        else if (is(w, "день")) c = "time set day";
        else if (has(l, "креатив")) c = "gamemode creative @s";
        else if (has(l, "выживани")) c = "gamemode survival @s";
        else if (has(l, "приключени")) c = "gamemode adventure @s";
        else if (has(l, "наблюдател")) c = "gamemode spectator @s";
        else if (has(l, "опыт")) c = "experience add @s " + Math.min(10000, Math.max(1, number(l, 1))) + " levels";
        if (c != null) {
            String result = c;
            return () -> run(player, result);
        }

        if (is(w, "летай", "летать", "полет")) {
            boolean enable = !has(l, "выключи", "отключи", "убери", "не лета");
            return () -> fly(player, enable);
        }
        if (give) return () -> tell(player, "Не знаю такой предмет. Напиши его ID, например: (бог) дай minecraft:shield");
        if (spawn) return () -> tell(player, "Не знаю такого моба. Пример: (бог) summon minecraft:fox");
        return null;
    }

    private static CommandSourceStack source(ServerPlayer player) {
        return player.createCommandSourceStack().withPermission(4);
    }

    private static void run(ServerPlayer player, String command) {
        player.getServer().getCommands().performPrefixedCommand(source(player), command);
    }

    private static void give(ServerPlayer player, String id, int count) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null || !ForgeRegistries.ITEMS.containsKey(key)) {
            tell(player, "Такого предмета нет: " + id);
            return;
        }
        Item item = ForgeRegistries.ITEMS.getValue(key);
        // /give refuses more than 100 stacks at once
        int limit = new ItemStack(item).getMaxStackSize() * 100;
        run(player, "give @s " + key + " " + Math.max(1, Math.min(count, limit)));
    }

    private static void summon(ServerPlayer player, String id, int count) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null || !ForgeRegistries.ENTITY_TYPES.containsKey(key)) {
            tell(player, "Такого существа нет: " + id);
            return;
        }
        int n = Math.max(1, Math.min(count, MAX_MOBS));
        CommandSourceStack quiet = source(player).withSuppressedOutput();
        for (int i = 0; i < n; i++)
            player.getServer().getCommands().performPrefixedCommand(quiet, "summon " + id + " ~ ~ ~");
        tell(player, "Призываю: " + id + " × " + n);
    }

    private static void removeGods(ServerPlayer player) {
        List<Entity> found = new ArrayList<>();
        for (Entity e : player.serverLevel().getAllEntities())
            if (e instanceof GodEntity) found.add(e);
        found.forEach(Entity::discard);
        tell(player, found.isEmpty() ? "Рядом нет бога." : "Я ухожу.");
    }

    private static void killMobs(ServerPlayer player, boolean onlyHostile) {
        List<Entity> found = new ArrayList<>();
        for (Entity e : player.serverLevel().getAllEntities())
            if (e instanceof Mob && !(e instanceof GodEntity) && (!onlyHostile || e instanceof Enemy)) found.add(e);
        found.forEach(Entity::kill);
        tell(player, "Убито мобов: " + found.size());
    }

    private static void fly(ServerPlayer player, boolean enable) {
        boolean always = player.isCreative() || player.isSpectator();
        player.getAbilities().mayfly = enable || always;
        if (!enable && !always) player.getAbilities().flying = false;
        player.onUpdateAbilities();
        tell(player, enable ? "Дважды нажми пробел, чтобы взлететь." : "Полёт выключен.");
    }

    private static String itemId(String l, String[] w) {
        for (String word : w) if (word.startsWith("minecraft:")) return word;

        String material = has(l, "незерит") ? "netherite" : has(l, "алмазн") ? "diamond"
                : has(l, "железн") ? "iron" : has(l, "золот") ? "golden"
                : has(l, "каменн") ? "stone" : has(l, "деревянн") ? "wooden" : null;

        if (is(w, "блок", "блока", "блоки", "блоков")) {
            if (has(l, "незерит")) return "minecraft:netherite_block";
            if (has(l, "алмаз")) return "minecraft:diamond_block";
            if (has(l, "золот")) return "minecraft:gold_block";
            if (has(l, "желез")) return "minecraft:iron_block";
            return null;
        }

        String tool = is(w, "меч", "меча", "мечи", "мечей") ? "sword" : has(l, "кирк") ? "pickaxe" : has(l, "топор") ? "axe"
                : has(l, "лопат") ? "shovel" : has(l, "мотыг") ? "hoe" : null;
        if (tool != null) return "minecraft:" + (material == null ? "diamond" : material) + "_" + tool;

        String armor = has(l, "шлем") ? "helmet" : has(l, "нагрудник") ? "chestplate"
                : has(l, "поножи", "штаны") ? "leggings" : has(l, "ботинк") ? "boots" : null;
        if (armor != null) {
            boolean exists = material != null && !material.equals("stone") && !material.equals("wooden");
            return "minecraft:" + (exists ? material : "diamond") + "_" + armor;
        }

        if (has(l, "яблок")) return has(l, "зачарован") ? "minecraft:enchanted_golden_apple"
                : has(l, "золот") ? "minecraft:golden_apple" : "minecraft:apple";
        if (has(l, "незерит")) return "minecraft:netherite_ingot";
        if (has(l, "алмаз")) return "minecraft:diamond";
        if (has(l, "золот")) return "minecraft:gold_ingot";
        if (has(l, "желез")) return "minecraft:iron_ingot";
        if (has(l, "тотем")) return "minecraft:totem_of_undying";
        if (has(l, "элитр")) return "minecraft:elytra";
        if (has(l, "бедрок")) return "minecraft:bedrock";
        if (has(l, "палк", "палок")) return "minecraft:stick";
        if (has(l, "стрел")) return "minecraft:arrow";
        if (is(w, "лук", "лука")) return "minecraft:bow";
        if (is(w, "еда", "еду", "еды", "мясо", "мяса")) return "minecraft:cooked_beef";
        return null;
    }

    private static String mobId(String l, String[] w) {
        for (String word : w) if (word.startsWith("minecraft:")) return word;
        String[][] mobs = {
                {"скелет-иссушител", "wither_skeleton"}, {"крипер", "creeper"}, {"эндермен", "enderman"}, {"дракон", "ender_dragon"},
                {"визер", "wither"}, {"иссушител", "wither"}, {"голем", "iron_golem"},
                {"зомби", "zombie"}, {"скелет", "skeleton"}, {"паук", "spider"},
                {"свин", "pig"}, {"овц", "sheep"}, {"овец", "sheep"}, {"коров", "cow"},
                {"жител", "villager"}, {"варден", "warden"}, {"волк", "wolf"}, {"кошк", "cat"}, {"кошек", "cat"},
                {"лошад", "horse"}, {"куриц", "chicken"}, {"молни", "lightning_bolt"}};
        for (String[] mob : mobs) if (l.contains(mob[0])) return "minecraft:" + mob[1];
        if (is(w, "кот", "кота", "котов", "котика")) return "minecraft:cat";
        return null;
    }

    private static int number(String s, int fallback) {
        Matcher m = COUNT.matcher(s);
        return m.find() ? Integer.parseInt(m.group(1)) : fallback;
    }

    /** Substring match, for word stems and phrases. */
    static boolean has(String s, String... parts) {
        for (String p : parts) if (s.contains(p)) return true;
        return false;
    }

    /** Whole word match, so that "создай" is not read as "дай". */
    static boolean is(String[] words, String... wanted) {
        for (String word : words) for (String x : wanted) if (word.equals(x)) return true;
        return false;
    }

    static void tell(ServerPlayer p, String message) {
        p.sendSystemMessage(Component.literal("§6[БОГ] §f" + message));
    }
}
