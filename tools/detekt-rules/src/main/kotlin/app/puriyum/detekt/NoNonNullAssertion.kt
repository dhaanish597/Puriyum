package app.puriyum.detekt

import io.gitlab.arturbosch.detekt.api.CodeSmell
import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.Debt
import io.gitlab.arturbosch.detekt.api.Entity
import io.gitlab.arturbosch.detekt.api.Issue
import io.gitlab.arturbosch.detekt.api.Rule
import io.gitlab.arturbosch.detekt.api.Severity
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtPostfixExpression

/**
 * Source of truth 26.5 forbids `!!`. detekt's own `UnsafeCallOnNullableType` needs type resolution,
 * which this build does not run, so this syntax-only rule enforces the same policy.
 */
class NoNonNullAssertion(
    config: Config = Config.empty,
) : Rule(config) {
    override val issue =
        Issue(
            id = "NoNonNullAssertion",
            severity = Severity.Defect,
            description = "The non-null assertion operator !! is forbidden.",
            debt = Debt.FIVE_MINS,
        )

    override fun visitPostfixExpression(expression: KtPostfixExpression) {
        super.visitPostfixExpression(expression)
        if (expression.operationToken == KtTokens.EXCLEXCL) {
            report(CodeSmell(issue, Entity.from(expression), "Replace !! with a null check or requireNotNull."))
        }
    }
}
