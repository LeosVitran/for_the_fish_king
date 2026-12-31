package com.forthefishking.client.gui;

import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.SpecimenData;

/**
 * Pure client-side filtering policy deciding whether a caught fish should pop up the non-blocking
 * decision card or immediately resolve automatically according to the user's configured mode.
 */
public final class CatchDecisionPolicy {

    public enum Action {
        PROMPT,
        AUTO_KEEP_SPECIMEN,
        AUTO_KEEP_LIVE,
        AUTO_FILLET
    }

    private CatchDecisionPolicy() {}

    public static Action evaluate(ModClientConfig.CatchDecisionMode mode, SpecimenData data) {
        return evaluate(mode, data, false, false, false);
    }

    public static Action evaluate(
            ModClientConfig.CatchDecisionMode mode,
            SpecimenData data,
            boolean hasLiveContainer,
            boolean autoKeepLiveNaturalMorphs,
            boolean autoKeepLiveFantasyMorphs
    ) {
        if (hasLiveContainer) {
            if (autoKeepLiveFantasyMorphs && data.variant().isFantasy()) {
                return Action.AUTO_KEEP_LIVE;
            }
            if (autoKeepLiveNaturalMorphs && data.variant().isRealistic()) {
                return Action.AUTO_KEEP_LIVE;
            }
        }

        return switch (mode) {
            case ALWAYS_PROMPT -> Action.PROMPT;
            case SMART_PROMPT -> {
                if (data.tier().isLargeOrAbove() || data.isPersonalRecord() || data.variant().isRareMorph()) {
                    yield Action.PROMPT;
                }
                yield Action.AUTO_FILLET;
            }
            case AUTO_TROPHY_ONLY -> {
                if (data.tier().isFishKing() || data.isPersonalRecord() || data.variant().isFantasy()) {
                    yield Action.AUTO_KEEP_SPECIMEN;
                }
                yield Action.AUTO_FILLET;
            }
        };
    }
}
