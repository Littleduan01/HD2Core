package com.myhd2.hd2protocol;

import java.util.List;
import java.util.Set;

/** Single source of truth for launch destinations, optional stratagem slots and grenade tokens. */
public final class LaunchAllowlist {

    private LaunchAllowlist() {
    }

    /** All seven approved launch entry points (six operation board slots plus cinder_radar test/legacy point). */
    public static final Set<String> TEST = Set.of(
            "cinder/cinder_rift", "cinder/cinder_shelf", "cinder/cinder_basin", "cinder/cinder_radar",
            "flare/flare_ridge", "flare/flare_caldera", "flare/flare_breach");

    /** Ordered optional stratagem IDs; order is part of the 32-bit option bitmask contract. */
    public static final List<String> OPTIONS = List.of(
            "hd2weapons:orbital_precision_strike",
            "hd2weapons:orbital_380mm_he_barrage",
            "hd2weapons:orbital_napalm_barrage",
            "hd2weapons:support_ac7",
            "hd2weapons:support_apw1",
            "hd2weapons:support_eat411",
            "hd2weapons:support_gl21",
            "hd2weapons:support_gr8",
            "hd2weapons:support_las98",
            "hd2weapons:support_m1000",
            "hd2weapons:support_m105",
            "hd2weapons:support_m206",
            "hd2weapons:support_mgx42",
            "hd2weapons:support_plas45",
            "hd2weapons:support_quasar",
            "hd2weapons:support_railgun",
            "hd2weapons:support_rl77",
            "hd2weapons:support_s11",
            "hd2weapons:bp6_hive");

    public static final Set<String> OPTION_SET = Set.copyOf(OPTIONS);

    public static final Set<String> GRENADES = Set.of("frag", "impact");
}
