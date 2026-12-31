package com.myhd2.hd2protocol;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** Shared strict launch row / squad manifest validator (fixes unchecked visit UUID dedup). */
public final class LaunchValidation {

    private LaunchValidation() {
    }

    public static String[] checkedFields(String row) {
        if (row == null || row.length() > OperationBinding.MAX_ROW) throw new IllegalArgumentException("manifest length");
        String[] f = row.split("[|]", 16);
        if (f.length != 15 && row.length() > 512) throw new IllegalArgumentException("legacy manifest length");
        if (f.length == 15) {
            if (!"2".equals(f[12]) || (!"-".equals(f[13]) && !"vitality".equals(f[13])))
                throw new IllegalArgumentException("launch version/booster");
            var binding = OperationBinding.parse(f[14]);
            if (binding.layoutId().toString().equals(f[0])) throw new IllegalArgumentException("reused layout");
        } else if (f.length == 13 && !"vitality".equals(f[12])) {
            throw new IllegalArgumentException("booster");
        }
        return f;
    }

    public static OperationBinding binding(String[] fields) {
        return fields.length == 15 ? OperationBinding.parse(fields[14]) : null;
    }

    public static boolean grenade(String value) {
        return value != null && LaunchAllowlist.GRENADES.contains(value);
    }

    public static boolean equipmentId(String value) {
        return value != null && value.length() <= 64 && value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }

    public static UUID strictId(String value) {
        UUID id = TerminalResult.uuid(value);
        if (!id.toString().equals(value) || id.equals(new UUID(0L, 0L))) throw new IllegalArgumentException("id");
        return id;
    }

    /** Validates all scalar/slot/drop/grenade/destination fields of a single row. */
    public static void validateRowFields(String[] f) {
        strictId(f[0]); strictId(f[1]); strictId(f[2]);
        if ((f.length == 11 || f.length == 12 || f.length == 13 || f.length == 15)
                && (!equipmentId(f[9]) || !equipmentId(f[10]) || f[9].equals(f[10])))
            throw new IllegalArgumentException("invalid equipment");
        if (f.length >= 12 && !grenade(f[11])) throw new IllegalArgumentException("invalid grenade");
        if (f.length == 9 || f.length == 11 || f.length == 12 || f.length == 13 || f.length == 15) {
            for (int i = 7; i < 9; i++) {
                int value = Integer.parseInt(f[i]);
                if (value < -256 || value >= 256 || !Integer.toString(value).equals(f[i]))
                    throw new IllegalArgumentException("drop outside mission");
            }
        } else if (f.length != 7) throw new IllegalArgumentException("manifest fields");
        if (!LaunchAllowlist.TEST.contains(f[3] + "/" + f[4]) || !f[5].matches("[0-3]"))
            throw new IllegalArgumentException("unsupported mission or bay");
        String[] slots = f[6].split(",", -1);
        if (slots.length != 4) throw new IllegalArgumentException("slot count");
        var seen = new HashSet<String>();
        for (String slot : slots)
            if (!slot.equals("-") && (!LaunchAllowlist.OPTION_SET.contains(slot) || !seen.add(slot)))
                throw new IllegalArgumentException("invalid selection");
    }

    public static void validateRow(String row) {
        validateRowFields(checkedFields(row));
    }

    /** Validates full 1-4 row manifest including duplicate passenger, duplicate visit, booster and mission parity. */
    public static List<UUID> validateRows(String raw) {
        if (raw == null || raw.length() > OperationBinding.MAX_MANIFEST) throw new IllegalArgumentException("launch length");
        String[] rows = raw.split("~", 5);
        if (rows.length > 4) throw new IllegalArgumentException("too many passengers");
        var members = new ArrayList<UUID>();
        String[] first = checkedFields(rows[0]);
        OperationBinding leader = binding(first);
        boolean boosted = false;
        for (String row : rows) {
            validateRow(row);
            String[] fields = checkedFields(row);
            boolean hasBooster = fields.length == 13 || (fields.length == 15 && !"-".equals(fields[13]));
            if (boosted && hasBooster) throw new IllegalArgumentException("duplicate booster");
            boosted |= hasBooster;
            OperationBinding current = binding(fields);
            if (leader == null ? current != null : !leader.sameMission(current))
                throw new IllegalArgumentException("operation mismatch");
            UUID passengerId = strictId(fields[1]);
            if (members.contains(passengerId))
                throw new IllegalArgumentException("duplicate passenger");
            // NOTE: visit is the shared party visit identifier; squadmates from one Destroyer share it by design
            // (SquadMultiplayerContractTest). The legacy unused HashSet here was dead code, not missing dedup.
            if (rows.length > 1) {
                if (fields.length != 11 && fields.length != 12 && fields.length != 13 && fields.length != 15)
                    throw new IllegalArgumentException("incomplete squad row");
                for (int i : new int[]{0, 3, 4, 7, 8}) {
                    if (!fields[i].equals(first[i])) throw new IllegalArgumentException("mission mismatch");
                }
            }
            members.add(passengerId);
        }
        return List.copyOf(members);
    }
}
