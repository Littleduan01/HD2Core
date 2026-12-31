package com.myhd2.hd2protocol;

import java.util.UUID;

/** Operation v2. The slot is shared, the previous-operation consent belongs to this passenger alone. */
public record OperationBinding(UUID sectorId, long revision, int slot, UUID layoutId, String template,
                               int templateVersion, int difficulty, UUID previousId, long previousRevision,
                               String layoutDigest) {
    private static final UUID NONE = new UUID(0L, 0L);
    public static final int M01_MINUTES = 180;

    /** Persisted v1 templates stay readable even when a different batch is being issued. */
    public static boolean supported(String template) {
        return template != null && switch (template) {
            case "M01","M02","M03","M04","M05","M06","M07","M08","M09","M10" -> true;
            default -> false;
        };
    }

    public static boolean validTrio(String a, String b, String c) {
        if (!supported(a) || !supported(b) || !supported(c)) return false;
        return "M01".equals(a) && a.equals(b) && a.equals(c)
                || !a.equals(b) && !a.equals(c) && !b.equals(c);
    }

    public static int minutes(String template) {
        if (!supported(template)) throw new IllegalArgumentException("unsupported operation duration");
        return M01_MINUTES;
    }
    public static final int MAX_ROW = 768;
    public static final int MAX_MANIFEST = MAX_ROW * 4 + 3;

    /** While browsing, the full insertion survey has not yet been generated. This form cannot be sent. */
    public OperationBinding(UUID sectorId, long revision, int slot, UUID layoutId, String template,
                            int templateVersion, int difficulty, UUID previousId, long previousRevision) {
        this(sectorId,revision,slot,layoutId,template,templateVersion,difficulty,previousId,previousRevision,null);
    }

    public OperationBinding withDigest(String digest) {
        if (digest == null) throw new IllegalArgumentException("missing survey digest");
        return new OperationBinding(sectorId,revision,slot,layoutId,template,templateVersion,difficulty,
                previousId,previousRevision,digest);
    }

    public OperationBinding {
        if (layoutDigest != null && !layoutDigest.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("invalid survey digest");
        if (sectorId == null || NONE.equals(sectorId) || revision < 1 || slot < 0 || slot >= 3
                || layoutId == null || NONE.equals(layoutId) || sectorId.equals(layoutId)
                || !supported(template) || templateVersion != 1 || difficulty != 10)
            throw new IllegalArgumentException("unsupported operation");
        if (previousId == null ? previousRevision != 0 : previousRevision < 1 || NONE.equals(previousId)
                || previousId.equals(sectorId) || previousId.equals(layoutId))
            throw new IllegalArgumentException("invalid switch confirmation");
    }

    public boolean sameMission(OperationBinding other) {
        return other != null && sectorId.equals(other.sectorId) && revision == other.revision
                && slot == other.slot && layoutId.equals(other.layoutId) && template.equals(other.template)
                && templateVersion == other.templateVersion && difficulty == other.difficulty
                && java.util.Objects.equals(layoutDigest, other.layoutDigest);
    }

    public String encode() {
        if (layoutDigest == null) throw new IllegalArgumentException("missing survey digest");
        return sectorId + "," + revision + "," + slot + "," + layoutId + "," + template + ","
                + templateVersion + "," + difficulty + "," + (previousId == null ? "-" : previousId)
                + "," + previousRevision + "," + layoutDigest;
    }

    public static OperationBinding parse(String raw) {
        if (raw == null || raw.length() > 256) throw new IllegalArgumentException("operation length");
        String[] f = raw.split(",", 11);
        if (f.length != 10) throw new IllegalArgumentException("operation fields");
        var binding = new OperationBinding(UUID.fromString(f[0]), Long.parseLong(f[1]), Integer.parseInt(f[2]),
                UUID.fromString(f[3]), f[4], Integer.parseInt(f[5]), Integer.parseInt(f[6]),
                "-".equals(f[7]) ? null : UUID.fromString(f[7]), Long.parseLong(f[8]),f[9]);
        if (!binding.encode().equals(raw)) throw new IllegalArgumentException("noncanonical operation");
        return binding;
    }
}
