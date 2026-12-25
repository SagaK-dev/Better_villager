package com.sagakenichi.tutorialvillager;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class TutorialVillagerPlugin extends JavaPlugin implements Listener, CommandExecutor {
    private final Map<String, TutorialNpc> npcs = new LinkedHashMap<>();
    private final Map<UUID, String> entityToNpc = new LinkedHashMap<>();

    record TutorialNpc(String id, String displayName, String message, String world,
                               double x, double y, double z, float yaw, float pitch) { }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!loadNpcs()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Objects.requireNonNull(getCommand("tutorialnpc"), "tutorialnpc command missing").setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        respawnAll();
        getLogger().info("TutorialVillager 1.0.1 enabled with " + npcs.size() + " NPCs.");
    }

    @Override
    public void onDisable() {
        removeSpawnedEntities();
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent event) {
        String id = entityToNpc.get(event.getRightClicked().getUniqueId());
        if (id == null) return;
        event.setCancelled(true);
        TutorialNpc npc = npcs.get(id);
        if (npc == null) return;
        Player player = event.getPlayer();
        player.sendMessage(ChatColor.GOLD + "[" + npc.displayName() + "]");
        for (String line : npc.message().replace("\\n", "\n").split("\n")) {
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', line.replace("%player%", player.getName())));
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (entityToNpc.containsKey(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Player only command.");
            return true;
        }
        if (!player.hasPermission("tutorialvillager.admin")) {
            player.sendMessage(ChatColor.RED + "権限がありません。");
            return true;
        }
        if (args.length == 0) { help(player); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("create") && args.length >= 4) {
            String id = normalizeId(args[1]);
            if (id.isBlank()) {
                player.sendMessage(ChatColor.RED + "IDには英数字・_・-を使用してください。");
                return true;
            }
            if (npcs.containsKey(id)) {
                player.sendMessage(ChatColor.RED + "ID「" + id + "」は既に使われています。別のIDを指定してください。");
                return true;
            }
            createNpc(player, id, args[2].replace('_', ' '), join(args, 3));
            return true;
        }
        if (sub.equals("createauto") && args.length >= 3) {
            String id = nextAutomaticId();
            createNpc(player, id, args[1].replace('_', ' '), join(args, 2));
            player.sendMessage(ChatColor.GRAY + "自動ID: " + id);
            return true;
        }
        if (sub.equals("message") && args.length >= 3) {
            String id = args[1].toLowerCase(Locale.ROOT);
            TutorialNpc old = npcs.get(id);
            if (old == null) { player.sendMessage(ChatColor.RED + "その村人はありません。"); return true; }
            npcs.put(id, new TutorialNpc(old.id(), old.displayName(), join(args, 2), old.world(), old.x(), old.y(), old.z(), old.yaw(), old.pitch()));
            saveNpcs();
            player.sendMessage(ChatColor.GREEN + "案内文を変更しました。");
            return true;
        }
        if (sub.equals("name") && args.length >= 3) {
            String id = args[1].toLowerCase(Locale.ROOT);
            TutorialNpc old = npcs.get(id);
            if (old == null) { player.sendMessage(ChatColor.RED + "その村人はありません。"); return true; }
            TutorialNpc updated = new TutorialNpc(old.id(), join(args, 2), old.message(), old.world(), old.x(), old.y(), old.z(), old.yaw(), old.pitch());
            removeEntity(id); npcs.put(id, updated); saveNpcs(); spawn(updated);
            player.sendMessage(ChatColor.GREEN + "表示名を変更しました。");
            return true;
        }
        if (sub.equals("move") && args.length >= 2) {
            String id = args[1].toLowerCase(Locale.ROOT);
            TutorialNpc old = npcs.get(id);
            if (old == null) { player.sendMessage(ChatColor.RED + "その村人はありません。"); return true; }
            Location loc = player.getLocation();
            TutorialNpc updated = new TutorialNpc(old.id(), old.displayName(), old.message(), loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch());
            removeEntity(id); npcs.put(id, updated); saveNpcs(); spawn(updated);
            player.sendMessage(ChatColor.GREEN + "村人を現在地へ移動しました。");
            return true;
        }
        if (sub.equals("remove") && args.length >= 2) {
            String id = args[1].toLowerCase(Locale.ROOT);
            TutorialNpc removed = npcs.remove(id);
            if (removed == null) player.sendMessage(ChatColor.RED + "その村人はありません。");
            else { removeEntity(id); saveNpcs(); player.sendMessage(ChatColor.YELLOW + "村人を削除しました。"); }
            return true;
        }
        if (sub.equals("list")) {
            player.sendMessage(ChatColor.AQUA + "チュートリアル村人: " + npcs.size());
            for (TutorialNpc npc : npcs.values()) player.sendMessage(ChatColor.GRAY + "- " + npc.id() + " : " + npc.displayName() + " (" + npc.world() + ")");
            return true;
        }
        if (sub.equals("reload")) {
            if (!loadNpcs()) {
                player.sendMessage(ChatColor.RED + "設定が破損しています。元ファイルを保護してプラグインを停止します。");
                getServer().getPluginManager().disablePlugin(this);
                return true;
            }
            reloadConfig(); removeSpawnedEntities(); respawnAll();
            player.sendMessage(ChatColor.GREEN + "設定を再読み込みしました。");
            return true;
        }
        help(player);
        return true;
    }


    private void createNpc(Player player, String id, String displayName, String message) {
        Location loc = player.getLocation();
        TutorialNpc npc = new TutorialNpc(id, displayName, message, loc.getWorld().getName(),
                loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch());
        npcs.put(id, npc);
        saveNpcs();
        spawn(npc);
        player.sendMessage(ChatColor.GREEN + "チュートリアル村人「" + displayName + "」を設置しました。ID: " + id);
        player.sendMessage(ChatColor.AQUA + "現在の登録数: " + npcs.size() + "体");
    }

    private String normalizeId(String input) {
        return input.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
    }

    private String nextAutomaticId() {
        int number = 1;
        while (npcs.containsKey("npc" + number)) number++;
        return "npc" + number;
    }

    private void spawn(TutorialNpc npc) {
        World world = getServer().getWorld(npc.world());
        if (world == null) { getLogger().warning("World not found for tutorial NPC " + npc.id() + ": " + npc.world()); return; }
        Villager villager = world.spawn(new Location(world, npc.x(), npc.y(), npc.z(), npc.yaw(), npc.pitch()), Villager.class);
        villager.setAI(false);
        villager.setInvulnerable(true);
        villager.setSilent(true);
        villager.setCollidable(false);
        villager.setRemoveWhenFarAway(false);
        villager.setCustomName(ChatColor.translateAlternateColorCodes('&', npc.displayName()));
        villager.setCustomNameVisible(true);
        entityToNpc.put(villager.getUniqueId(), npc.id());
    }

    private void respawnAll() { for (TutorialNpc npc : npcs.values()) spawn(npc); }

    private void removeEntity(String id) {
        UUID found = null;
        for (Map.Entry<UUID, String> entry : entityToNpc.entrySet()) if (entry.getValue().equals(id)) { found = entry.getKey(); break; }
        if (found != null) {
            Entity entity = getServer().getEntity(found);
            if (entity != null) entity.remove();
            entityToNpc.remove(found);
        }
    }

    private void removeSpawnedEntities() {
        for (UUID uuid : new ArrayList<>(entityToNpc.keySet())) {
            Entity entity = getServer().getEntity(uuid);
            if (entity != null) entity.remove();
        }
        entityToNpc.clear();
    }

    private boolean loadNpcs() {
        try {
            Map<String, TutorialNpc> loaded = readNpcs(new File(getDataFolder(), "config.yml"));
            npcs.clear();
            npcs.putAll(loaded);
            return true;
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException exception) {
            // Never allow a later command to overwrite an incomplete or unreadable registry.
            getLogger().severe("Invalid NPC configuration; original file preserved: "
                    + (exception instanceof IllegalArgumentException
                    ? exception.getMessage() : exception.getClass().getSimpleName()));
            return false;
        }
    }

    static Map<String, TutorialNpc> readNpcs(File file) throws IOException, InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.load(file);
        List<?> rows = config.getList("npcs");
        if (rows == null) throw new IllegalArgumentException("npcs must be a list");
        Map<String, TutorialNpc> loaded = new LinkedHashMap<>();
        for (int i = 0; i < rows.size(); i++) {
            try {
                if (!(rows.get(i) instanceof String line)) throw new IllegalArgumentException();
                String[] fields = line.split("\\|", -1);
                if (fields.length != 9 || !fields[0].matches("[a-z0-9_-]+") || fields[3].isBlank()) {
                    throw new IllegalArgumentException();
                }
                TutorialNpc npc = new TutorialNpc(fields[0], decode(fields[1]), decode(fields[2]),
                        fields[3], Double.parseDouble(fields[4]), Double.parseDouble(fields[5]),
                        Double.parseDouble(fields[6]), Float.parseFloat(fields[7]), Float.parseFloat(fields[8]));
                if (!Double.isFinite(npc.x()) || !Double.isFinite(npc.y()) || !Double.isFinite(npc.z())
                        || !Float.isFinite(npc.yaw()) || !Float.isFinite(npc.pitch())
                        || loaded.putIfAbsent(npc.id(), npc) != null) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException malformed) {
                // Report only the row index, not potentially private tutorial text.
                throw new IllegalArgumentException("invalid NPC row " + (i + 1));
            }
        }
        return loaded;
    }

    private void saveNpcs() {
        List<String> lines = new ArrayList<>();
        for (TutorialNpc n : npcs.values()) lines.add(String.join("|", n.id(), encode(n.displayName()), encode(n.message()), n.world(), String.valueOf(n.x()), String.valueOf(n.y()), String.valueOf(n.z()), String.valueOf(n.yaw()), String.valueOf(n.pitch())));
        getConfig().set("npcs", lines);
        saveConfig();
    }

    private String join(String[] args, int start) {
        StringBuilder builder = new StringBuilder();
        for (int i = start; i < args.length; i++) { if (i > start) builder.append(' '); builder.append(args[i]); }
        return builder.toString();
    }
    private String encode(String value) { return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8)); }
    private static String decode(String value) { return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8); }

    private void help(Player player) {
        player.sendMessage(ChatColor.AQUA + "TutorialVillager コマンド");
        player.sendMessage(ChatColor.YELLOW + "/tutorialnpc create <ID> <表示名> <文章>");
        player.sendMessage(ChatColor.YELLOW + "/tutorialnpc createauto <表示名> <文章>  §7(自動IDで追加)");
        player.sendMessage(ChatColor.GRAY + "表示名の空白は _、文章の改行は \\n、色は &a などを使用できます。");
        player.sendMessage(ChatColor.YELLOW + "/tutorialnpc message <ID> <文章>");
        player.sendMessage(ChatColor.YELLOW + "/tutorialnpc name <ID> <表示名>");
        player.sendMessage(ChatColor.YELLOW + "/tutorialnpc move <ID>");
        player.sendMessage(ChatColor.YELLOW + "/tutorialnpc remove <ID> /tutorialnpc list /tutorialnpc reload");
    }
}
