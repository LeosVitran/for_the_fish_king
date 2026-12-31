package com.forthefishking.fishing.reeling;



/**
 * Behavioral phase of a hooked fish during the 3D line-tension reeling fight.
 */
public enum FishBehaviorState {
    /** Calm / yielding phase: safe white-line window to reel fast. */
    RESTING,
    /** Lateral swimming pull: yellow-line phase rewarding counter-pulling and feathering reel. */
    PULLING,
    /** Violent sprint / headshake burst: red-line danger phase requiring slack release. */
    THRASHING,
    /** Stamina depleted: fish is exhausted and yields smoothly to the shore. */
    EXHAUSTED;

}
