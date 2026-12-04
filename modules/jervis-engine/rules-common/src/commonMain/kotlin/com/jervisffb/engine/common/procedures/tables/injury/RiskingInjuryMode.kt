package com.jervisffb.engine.common.procedures.tables.injury

enum class RiskingInjuryMode {
    PLACED_PRONE, // Not really an Injury, but easier to track through this
    FALLING_OVER,
    KNOCKED_DOWN,
    PUSHED_INTO_CROWD, // Or fallen through a Trapdoor
    FOUL,
    HIT_BY_ROCK,
    HIT_WHILE_PRONE, // Armour-only hit against an already Prone or Stunned player
    // Player is injured after being thrown (normally the same as Falling Over),
    // but we need to know the difference in order to trigger turnovers
    // correctly.
    BAD_LANDING,
    STAB, // Armour/Injury is rolled as part of a Stab
    PROJECTILE_VOMIT, // Armour/Injury is rolled as part of a Projectile Vomit attack
    CHAINSAW, // Armour/Injury is rolled as part of a Chainsaw attack
    FIREBALL, // Armour/Injury is rolled as part of a Fireball
    KICK_TEAM_MATE_FUMBLE,
}
