package com.jervisffb.engine.bb2025.procedures.actions.launchteammate

import com.jervisffb.engine.actions.D6Result
import com.jervisffb.engine.bb2025.context.AlwaysHungryContext
import com.jervisffb.engine.commands.Command
import com.jervisffb.engine.common.procedures.dicerolls.D6WithPlayerRerollProcedure
import com.jervisffb.engine.common.procedures.dicerolls.RerollData
import com.jervisffb.engine.fsm.Node
import com.jervisffb.engine.model.Game
import com.jervisffb.engine.model.Player
import com.jervisffb.engine.model.context.ProcedureContext
import com.jervisffb.engine.model.context.assertContext
import com.jervisffb.engine.model.context.getContext
import com.jervisffb.engine.rules.DiceRollType
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.procedures.D6DieRoll

object AlwaysHungrySquirmFreeRoll: D6WithPlayerRerollProcedure() {
    override val rollType: DiceRollType = DiceRollType.ALWAYS_HUNGRY_EAT_ATTEMPT
    override val initialNode: Node get() = RollDie
    override fun onEnterRollProcedure(state: Game, rules: Rules): Command? = null
    override fun onExitRollProcedure(state: Game, rules: Rules): Command? = null
    override fun getActionOwner(state: Game): Player = state.getContext<AlwaysHungryContext>().thrower
    override fun isValid(state: Game, rules: Rules) = state.assertContext<AlwaysHungryContext>()

    override val RollDie = object : AbstractRollDie() {
        override fun updateContext(state: Game, rules: Rules, d6: D6Result): ProcedureContext {
            val context = state.getContext<AlwaysHungryContext>()
            return context.copy(
                squirmFreeRoll = D6DieRoll.create(d6),
                squirmedFree = calculateSquirmedFree(d6)
            )
        }
    }

    override val ChooseReRollSource = object : AbstractChooseRerollSource() {
        override fun getRerollData(state: Game, rules: Rules): RerollData {
            val context = state.getContext<AlwaysHungryContext>()
            return RerollData(context.thrower, context.isHungryRoll!!, context.squirmedFree)
        }
    }

    override val ReRollDie = object : AbstractReRollDie() {
        override fun updateContext(state: Game, rules: Rules, d6: D6Result): ProcedureContext {
            val rollResultContext = state.getContext<AlwaysHungryContext>()
            return rollResultContext.copy(
                squirmFreeRoll = rollResultContext.isHungryRoll!!.copyReroll(
                    rerollSource = state.getRerollContext().source,
                    rerolledResult = d6,
                ),
                squirmedFree = calculateSquirmedFree(d6)
            )
        }
    }

    private fun calculateSquirmedFree(d6: D6Result): Boolean {
        val target = 2
        val squirmedFree = (d6.value >= target)
        return squirmedFree
    }
}
