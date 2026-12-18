package app.puriyum.detekt

import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.RuleSet
import io.gitlab.arturbosch.detekt.api.RuleSetProvider

/** Registers the Puriyum detekt rules under the rule set id `puriyum`. */
class PuriyumRuleSetProvider : RuleSetProvider {
    override val ruleSetId: String = "puriyum"

    override fun instance(config: Config): RuleSet =
        RuleSet(
            ruleSetId,
            listOf(
                NoHardcodedComposeText(config),
                NoNonNullAssertion(config),
                NoRunBlocking(config),
            ),
        )
}
