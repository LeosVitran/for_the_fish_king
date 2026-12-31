package com.forthefishking.fishing.reeling;



/**
 * Terminal outcome of a 3D line-tension reeling session.
 */
public enum ReelingOutcome {
    /** Fish was successfully reeled in and landed. */
    CAUGHT,
    /** Line overstressed in the red zone and snapped (damages rod 2-3, keeps bait). */
    SNAPPED,
    /** Fish ran beyond the maximum line distance and threw the hook. */
    ESCAPED,
    /** Session cancelled (hotbar switch, death, logout, dimension change, or player abort). */
    CANCELLED;

}
