package app.puriyum.detekt

import io.gitlab.arturbosch.detekt.api.CodeSmell
import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.Debt
import io.gitlab.arturbosch.detekt.api.Entity
import io.gitlab.arturbosch.detekt.api.Issue
import io.gitlab.arturbosch.detekt.api.Rule
import io.gitlab.arturbosch.detekt.api.Severity
import org.jetbrains.kotlin.psi.KtCallExpression

/** Source of truth 26.5: `runBlocking` is allowed in tests only (the config excludes test source sets). */
class NoRunBlocking(
    config: Config = Config.empty,
) : Rule(config) {
    override val issue =
        Issue(
            id = "NoRunBlocking",
            severity = Severity.Defect,
            description = "runBlocking blocks a thread and is allowed in tests only.",
            debt = Debt.FIVE_MINS,
        )

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        if (expression.calleeExpression?.text == "runBlocking") {
            report(CodeSmell(issue, Entity.from(expression), "Use a suspending call or a coroutine scope instead."))
        }
    }
}
