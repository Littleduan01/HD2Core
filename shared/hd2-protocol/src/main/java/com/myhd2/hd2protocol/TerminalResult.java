package com.myhd2.hd2protocol;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.UUID;

/**
 * Unified schema-1 terminal result record for both hops of the mission result contract:
 * world-local JSON terminal record (parse(UUID, String)) and flat control-plane map (parse(Map)).
 */
public record TerminalResult(UUID mission, UUID owner, UUID attempt, String outcome, long tick,
                             List<UUID> extracted, List<UUID> behind, int kills, long credits,
                             String primary, String secondary, boolean anyFailed, int living, boolean wiped) {
    public static final int MAX_BYTES = 8192;

    public TerminalResult {
        extracted = List.copyOf(extracted);
        behind = List.copyOf(behind);
    }

    /** Compatibility constructor for the 10-field world-local result shape. */
    public TerminalResult(UUID attempt, String outcome, long tick, List<UUID> extracted,
                          List<UUID> leftBehind, String primary, String secondary,
                          boolean anyFailed, int living, boolean wiped) {
        this(null, null, attempt, outcome, tick, extracted, leftBehind, 0, 0L, primary, secondary, anyFailed, living, wiped);
    }

    /** Alias matching legacy Game field name. */
    public List<UUID> leftBehind() { return behind; }

    public Map<String, String> toFlatTerminalFields() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("schema", "1");
        fields.put("attemptId", attempt.toString());
        fields.put("outcome", outcome);
        fields.put("completionTick", Long.toString(tick));
        fields.put("extracted", String.join(",", extracted.stream().map(UUID::toString).toList()));
        fields.put("leftBehind", String.join(",", behind.stream().map(UUID::toString).toList()));
        fields.put("objectivePrimary", primary);
        fields.put("objectiveSecondary", secondary);
        fields.put("anyFailed", Boolean.toString(anyFailed));
        fields.put("living", Integer.toString(living));
        fields.put("wiped", Boolean.toString(wiped));
        return fields;
    }

    public static UUID uuid(Object value) {
        if (!(value instanceof String s)) throw new IllegalArgumentException("expected UUID string");
        UUID id = UUID.fromString(s);
        if (!id.toString().equalsIgnoreCase(s)) throw new IllegalArgumentException("invalid UUID");
        return id;
    }

    public static void checkSize(String text) {
        if (text == null || text.length() > MAX_BYTES || text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IllegalArgumentException("terminal size exceeds 8 KiB");
    }

    public static TerminalResult parse(UUID missionId, String raw) {
        checkSize(raw);
        Map<String,Object> data = Json.parseObject(raw, 8);
        if (integer(data, "schema") != 1) throw new IllegalArgumentException("unknown schema");
        if (!uuid(data.get("missionId")).equals(missionId)) throw new IllegalArgumentException("missionId mismatch");
        UUID attempt = uuid(data.get("attemptId"));
        long tick = integer(data, "completionTick");
        List<UUID> extracted = players(data, "extracted");
        List<UUID> left = players(data, "leftBehind");
        if (!Collections.disjoint(extracted, left)) throw new IllegalArgumentException("overlapping participants");
        var objectives = object(data.get("objectives"));
        var summaries = list(objectives, "summaries");
        for (Object entry : summaries) {
            var summary = object(entry);
            string(summary, "id");
            string(summary, "state");
        }
        if (objectives.containsKey("truncated")) bool(objectives, "truncated");
        var life = object(data.get("life"));
        int living = count(life, "living");
        count(life, "waiting");
        count(life, "podsInbound");
        count(life, "reinforcements");
        boolean wiped = bool(life, "wiped");
        String outcome = switch (string(data, "outcome")) {
            case "EXTRACTED" -> extracted.isEmpty() ? "FAILED_EMPTY" : "EXTRACTED";
            case "SQUAD_WIPED", "none" -> {
                if (!wiped) throw new IllegalArgumentException("missing wipe evidence");
                yield "WIPED";
            }
            case "WORLD_UNLOADED", "MISSION_CANCELLED" -> "CANCELLED";
            case "FINAL_SNAPSHOT_UNAVAILABLE" -> "FAILED_NO_SNAPSHOT";
            default -> throw new IllegalArgumentException("unknown terminal outcome");
        };
        if (!outcome.equals("EXTRACTED") && !extracted.isEmpty())
            throw new IllegalArgumentException("failure lists extracted players");
        return new TerminalResult(attempt, outcome, tick, extracted, left, ratio(objectives, "primary"),
                ratio(objectives, "secondary"), bool(objectives, "anyFailed"), living, wiped);
    }

    public static TerminalResult failure(String outcome, long tick, Collection<UUID> participants) {
        if (!Set.of("CANCELLED", "TIMEOUT", "DEBUG_EXTRACT").contains(outcome))
            throw new IllegalArgumentException("unsupported local outcome");
        if (participants.size() > 16) throw new IllegalArgumentException("local roster exceeds limit");
        return new TerminalResult(UUID.randomUUID(), outcome, tick, List.of(), List.copyOf(participants),
                "0/0", "0/0", false, 0, false);
    }


    public static TerminalResult parse(Map<String,String> fields) {
        require("1".equals(fields.get("schema")), "unsupported schema");
        UUID mission = uuid(fields.get("missionId"));
        UUID owner = uuid(fields.get("playerUuid"));
        UUID attempt = uuid(fields.get("attemptId"));
        String outcome = Objects.requireNonNull(fields.get("outcome"));
        boolean success = bool(fields.get("success"));
        boolean valid = switch (outcome) {
            case "EXTRACTED" -> success;
            case "FAILED_EMPTY", "WIPED", "CANCELLED", "FAILED_NO_SNAPSHOT", "TIMEOUT", "DEBUG_EXTRACT" -> !success;
            default -> false;
        };
        require(valid, "outcome/success mismatch");
        List<UUID> extracted = players(fields.get("extracted"));
        List<UUID> behind = players(fields.get("leftBehind"));
        require(java.util.Collections.disjoint(extracted, behind), "overlapping roster");
        require(success == !extracted.isEmpty(), "outcome/roster mismatch");
        int kills = Integer.parseInt(fields.get("kills"));
        long credits = Long.parseLong(fields.get("credits"));
        long full = (long) kills * 10;
        require(kills >= 0 && credits >= 0 && (success
                ? credits == full || credits == full / extracted.size()
                : credits == 0), "invalid reward");
        long tick = Long.parseLong(fields.get("completionTick"));
        int living = Integer.parseInt(fields.get("living"));
        boolean wiped = bool(fields.get("wiped"));
        require(tick >= 0 && living >= 0 && (!"WIPED".equals(outcome) || wiped), "invalid snapshot");
        return new TerminalResult(mission, owner, attempt, outcome, tick, extracted, behind, kills, credits,
                ratio(fields.get("objectivePrimary")), ratio(fields.get("objectiveSecondary")),
                bool(fields.get("anyFailed")), living, wiped);
    }

    private static String ratio(String s) {
        require(s != null && s.matches("[0-9]{1,10}/[0-9]{1,10}"), "invalid objective summary");
        String[] pair = s.split("/");
        require(Long.parseLong(pair[0]) <= Long.parseLong(pair[1]), "invalid objective count");
        return s;
    }

    private static boolean bool(String s) {
        require("true".equals(s) || "false".equals(s), "invalid boolean");
        return "true".equals(s);
    }

    private static List<UUID> players(String s) {
        Objects.requireNonNull(s);
        if (s.isEmpty()) return List.of();
        String[] parts = s.split(",", -1);
        require(parts.length <= 16, "roster exceeds limit");
        var out = new ArrayList<UUID>();
        for (String part : parts) out.add(uuid(part));
        require(new HashSet<>(out).size() == out.size(), "duplicate participant");
        return out.stream().sorted().toList();
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }


    private static String csv(List<UUID> players) {
        return String.join(",", players.stream().map(UUID::toString).toList());
    }

    private static List<UUID> players(Map<?,?> data, String key) {
        LinkedHashSet<UUID> ids = new LinkedHashSet<>();
        for (Object value : list(data, key)) {
            if (!ids.add(uuid(value))) throw new IllegalArgumentException("duplicate participant");
        }
        return List.copyOf(ids);
    }

    private static String ratio(Map<?,?> map, String key) {
        String value = string(map, key);
        if (!value.matches("[0-9]{1,10}/[0-9]{1,10}")) throw new IllegalArgumentException(key);
        String[] parts = value.split("/");
        if (Long.parseLong(parts[0]) > Long.parseLong(parts[1])) throw new IllegalArgumentException(key);
        return value;
    }

    private static String string(Map<?,?> data, String key) {
        if (data.get(key) instanceof String s && !s.isBlank()) return s;
        throw new IllegalArgumentException(key);
    }

    private static Map<?,?> object(Object value) {
        if (value instanceof Map<?,?> m) return m;
        throw new IllegalArgumentException("expected object");
    }

    private static boolean bool(Map<?,?> data, String key) {
        if (data.get(key) instanceof Boolean b) return b;
        throw new IllegalArgumentException(key);
    }

    private static long integer(Map<?,?> data, String key) {
        if (data.get(key) instanceof Long v && v >= 0) return v;
        throw new IllegalArgumentException(key);
    }

    private static int count(Map<?,?> data, String key) {
        long value = integer(data, key);
        if (value > Integer.MAX_VALUE) throw new IllegalArgumentException(key);
        return (int)value;
    }

    private static List<?> list(Map<?,?> data, String key) {
        if (data.get(key) instanceof List<?> l && l.size() <= 16) return l;
        throw new IllegalArgumentException(key);
    }

    public String personalOutcome(UUID player) {
        if (extracted.contains(player)) return "EXTRACTED";
        return outcome.equals("EXTRACTED") ? "LEFT_BEHIND" : outcome;
    }

    public List<UUID> participants() {
        var players = new ArrayList<>(extracted);
        players.addAll(behind);
        if (owner != null && !players.contains(owner)) players.add(owner);
        return players;
    }

    /** All record components are validated scalars or sorted UUID lists. */
    public String fingerprint() {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(String.join("|", "1", mission.toString(), owner.toString(), attempt.toString(), outcome,
                            Long.toString(tick), extracted.toString(), behind.toString(), Integer.toString(kills),
                            Long.toString(credits), primary, secondary, Boolean.toString(anyFailed),
                            Integer.toString(living), Boolean.toString(wiped)).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
