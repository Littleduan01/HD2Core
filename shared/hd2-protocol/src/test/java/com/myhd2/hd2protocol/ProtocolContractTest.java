package com.myhd2.hd2protocol;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Pure-JDK offline contract checks for shared Phase 4 protocol classes (no MC/Bukkit/Velocity deps). */
public final class ProtocolContractTest {

    private static int checks = 0;

    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
        checks++;
    }

    private static void reject(Runnable r, String label) {
        try {
            r.run();
        } catch (IllegalArgumentException expected) {
            checks++;
            return;
        }
        throw new AssertionError("accepted invalid input: " + label);
    }

    private static String row(UUID mission, UUID owner, UUID visit) {
        return mission + "|" + owner + "|" + visit + "|cinder|cinder_rift|0|-,-,-,-|10|20|hd2weapons:ar61|hd2weapons:rep88";
    }

    public static void main(String[] args) {
        check(LaunchAllowlist.TEST.size() == 7 && LaunchAllowlist.TEST.contains("cinder/cinder_radar"),
                "7-point TEST allowlist incl. cinder_radar");
        check(LaunchAllowlist.OPTIONS.size() == 19
                && LaunchAllowlist.OPTIONS.get(0).equals("hd2weapons:orbital_precision_strike")
                && LaunchAllowlist.OPTIONS.get(18).equals("hd2weapons:bp6_hive"), "19 ordered OPTIONS");
        check(LaunchAllowlist.GRENADES.equals(java.util.Set.of("frag", "impact")), "grenade tokens");

        UUID m = UUID.fromString("11111111-1111-4111-8111-111111111111");
        UUID u1 = UUID.fromString("22222222-2222-4222-8222-222222222222");
        UUID u2 = UUID.fromString("33333333-3333-4333-8333-333333333333");
        UUID v1 = UUID.fromString("44444444-4444-4444-8444-444444444444");
        UUID v2 = UUID.fromString("55555555-5555-4555-8555-555555555555");

        List<UUID> members = LaunchValidation.validateRows(row(m, u1, v1) + "~" + row(m, u2, v2));
        check(members.equals(List.of(u1, u2)), "distinct visits accepted");

        // Shared visit UUID across distinct squadmates from the same Destroyer is VALID by design.
        check(LaunchValidation.validateRows(row(m, u1, v1) + "~" + row(m, u2, v1)).size() == 2,
                "shared visit UUID across squad members accepted (party visit semantics)");
        reject(() -> LaunchValidation.validateRows(row(m, u1, v1) + "~" + row(m, u1, v2)), "duplicate passenger");

        check(ControlAuth.secretMatches("secret-abc", "secret-abc"), "matching secret");
        check(!ControlAuth.secretMatches("secret-abc", "secret-abd"), "mismatching secret");
        check(!ControlAuth.secretMatches("short", "longer-secret"), "length mismatch secret");
        check(!ControlAuth.secretMatches(null, "x") && !ControlAuth.secretMatches("x", null), "null secret");

        Map<String, Object> obj = Json.parseObject("{\"a\":[1,2],\"b\":\"x\\n你好\"}");
        check(obj.get("a") instanceof List<?> l && l.size() == 2 && l.get(0).equals(1L), "nested numbers parse as Long");
        reject(() -> Json.parse("{\"a\":1,\"a\":2}"), "duplicate JSON key");
        reject(() -> Json.parse("[[[[[[[[[[1]]]]]]]]]]", 8), "depth > 8 rejected at depth 8");
        check(Json.parse("[[[[[[[[[[1]]]]]]]]]]", 16) instanceof List<?>, "depth 10 allowed at maxDepth 16");
        reject(() -> Json.parseFlat("{\"a\":[1]}"), "flat array rejected");
        reject(() -> Json.parseFlat("{\"a\":1,\"a\":2}"), "flat duplicate rejected");
        reject(() -> Json.parseFlat("{\"a\":true} trailing"), "flat trailing rejected");
        String encoded = Json.obj("v", "a\"\nb,中国", "n", 17);
        check(Json.parseFlat(encoded).get("v").equals("a\"\nb,中国")
                && Json.parseFlat(encoded).get("n").equals("17"), "Json.obj -> parseFlat roundtrip");

        UUID att = UUID.fromString("66666666-6666-4666-8666-666666666666");
        Map<String, String> wire = new java.util.LinkedHashMap<>();
        wire.put("schema", "1"); wire.put("missionId", m.toString()); wire.put("playerUuid", u1.toString());
        wire.put("attemptId", att.toString()); wire.put("outcome", "EXTRACTED"); wire.put("success", "true");
        wire.put("extracted", u1.toString()); wire.put("leftBehind", ""); wire.put("kills", "3"); wire.put("credits", "30");
        wire.put("completionTick", "42"); wire.put("objectivePrimary", "2/3"); wire.put("objectiveSecondary", "0/2");
        wire.put("anyFailed", "false"); wire.put("living", "1"); wire.put("wiped", "false");
        TerminalResult r = TerminalResult.parse(wire);
        check(r.extracted().equals(List.of(u1)) && r.leftBehind().isEmpty() && r.credits() == 30, "flat TerminalResult parse");
        check("EXTRACTED".equals(r.personalOutcome(u1)), "personalOutcome extracted");
        check(r.toFlatTerminalFields().size() == 11 && r.fingerprint().length() == 64, "flat terminal fields & fingerprint");

        System.out.println("PASS ProtocolContractTest: " + checks + " checks (shared-visit semantics, ControlAuth, strict Json, allowlist, TerminalResult)");
    }
}
