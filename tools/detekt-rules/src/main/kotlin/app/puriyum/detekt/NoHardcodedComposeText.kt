package app.puriyum.detekt

import io.gitlab.arturbosch.detekt.api.CodeSmell
import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.Debt
import io.gitlab.arturbosch.detekt.api.Entity
import io.gitlab.arturbosch.detekt.api.Issue
import io.gitlab.arturbosch.detekt.api.Rule
import io.gitlab.arturbosch.detekt.api.Severity
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtEscapeStringTemplateEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtValueArgument

/**
 * INV-10: every user-visible string lives in `values/` and `values-ta/`.
 *
 * Scope (syntax only, no type resolution):
 * - the first positional argument of a call to `Text(...)`;
 * - any call argument named `text`, `contentDescription` or `label`.
 *
 * A string counts as a literal when it is not empty and has only plain characters and escapes such as
 * `\n`; templates with `$name` or `${expr}` are not reported. Other parameter names (`title`, `hint`,
 * `placeholder`) and strings built outside the call are not checked. The rule is enabled for feature
 * modules only, through `includes` in `config/detekt/detekt.yml`.
 */
class NoHardcodedComposeText(
    config: Config = Config.empty,
) : Rule(config) {
    override val issue =
        Issue(
            id = "NoHardcodedComposeText",
            severity = Severity.Defect,
            description = "User-visible text must use a string resource, not a literal (INV-10).",
            debt = Debt.FIVE_MINS,
        )

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val isText = expression.calleeExpression?.text == TEXT_FUNCTION
        expression.valueArguments
            .filter { argument -> isCheckedArgument(argument, isText, expression) }
            .filter { argument -> argument.getArgumentExpression()?.let(::isLiteral) == true }
            .forEach { argument ->
                report(
                    CodeSmell(
                        issue,
                        Entity.from(argument.asElement()),
                        "A hard-coded string is passed to ${expression.calleeExpression?.text}. " +
                            "Use stringResource(R.string.…) instead.",
                    ),
                )
            }
    }

    private fun isCheckedArgument(
        argument: KtValueArgument,
        isText: Boolean,
        call: KtCallExpression,
    ): Boolean {
        val name = argument.getArgumentName()?.asName?.asString()
        return when {
            name != null -> name in CHECKED_NAMES
            else -> isText && call.valueArguments.firstOrNull() === argument
        }
    }

    private fun isLiteral(expression: KtExpression): Boolean =
        expression is KtStringTemplateExpression &&
            expression.entries.isNotEmpty() &&
            expression.entries.all { it is KtLiteralStringTemplateEntry || it is KtEscapeStringTemplateEntry }

    private companion object {
        const val TEXT_FUNCTION = "Text"
        val CHECKED_NAMES = setOf("text", "contentDescription", "label")
    }
}
