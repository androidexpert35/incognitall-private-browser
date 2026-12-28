package com.tony.incognitall.data.browser

import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.BrowserPromptResponse
import com.tony.incognitall.domain.model.DateTimePromptType
import com.tony.incognitall.domain.model.PromptChoice
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AuthPrompt.AuthOptions
import org.mozilla.geckoview.GeckoSession.PromptDelegate.BasePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import java.net.URI

/**
 * Translates Gecko's page prompts into [BrowserPrompt]s and the user's answers back into Gecko
 * responses.
 *
 * Popups and redirects are always denied. Prompt types without an override, file upload among
 * them, keep GeckoView's default of being dismissed.
 *
 * @property queue Holds each prompt until it is answered or dismissed.
 */
internal class GeckoPromptDelegate(
    private val queue: BrowserPromptQueue,
) : PromptDelegate {

    override fun onPopupPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.PopupPrompt,
    ): GeckoResult<PromptResponse> = GeckoResult.fromValue(prompt.confirm(AllowOrDeny.DENY))

    override fun onRedirectPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.RedirectPrompt,
    ): GeckoResult<PromptResponse> = GeckoResult.fromValue(prompt.confirm(AllowOrDeny.DENY))

    override fun onAlertPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.AlertPrompt,
    ): GeckoResult<PromptResponse> = ask(
        prompt = prompt,
        toModel = { id, alert ->
            BrowserPrompt.Alert(id, alert.title.orEmpty(), alert.message.orEmpty())
        },
        // An alert has no answer to report, so accepting it and dismissing it are the same.
        toResponse = { _, _ -> null },
    )

    override fun onButtonPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.ButtonPrompt,
    ): GeckoResult<PromptResponse> = ask(
        prompt = prompt,
        toModel = { id, confirm ->
            BrowserPrompt.Confirm(id, confirm.title.orEmpty(), confirm.message.orEmpty())
        },
        toResponse = { confirm, response ->
            when (response) {
                BrowserPromptResponse.Accepted ->
                    confirm.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE)
                BrowserPromptResponse.Declined ->
                    confirm.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE)
                else -> null
            }
        },
    )

    override fun onTextPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.TextPrompt,
    ): GeckoResult<PromptResponse> = ask(
        prompt = prompt,
        toModel = { id, text ->
            BrowserPrompt.Text(
                id = id,
                title = text.title.orEmpty(),
                message = text.message.orEmpty(),
                defaultValue = text.defaultValue.orEmpty(),
            )
        },
        toResponse = { text, response ->
            (response as? BrowserPromptResponse.Value)?.let { text.confirm(it.value) }
        },
    )

    override fun onAuthPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.AuthPrompt,
    ): GeckoResult<PromptResponse> = ask(
        prompt = prompt,
        toModel = { id, auth ->
            BrowserPrompt.Credentials(
                id = id,
                host = auth.authOptions.uri.hostOrEmpty(),
                username = auth.authOptions.username.orEmpty(),
                isPasswordOnly = auth.hasFlag(AuthOptions.Flags.ONLY_PASSWORD),
                isRetry = auth.hasFlag(AuthOptions.Flags.PREVIOUS_FAILED),
            )
        },
        toResponse = { auth, response ->
            (response as? BrowserPromptResponse.Credentials)?.let { credentials ->
                if (auth.hasFlag(AuthOptions.Flags.ONLY_PASSWORD)) {
                    auth.confirm(credentials.password)
                } else {
                    auth.confirm(credentials.username, credentials.password)
                }
            }
        },
    )

    override fun onChoicePrompt(
        session: GeckoSession,
        prompt: PromptDelegate.ChoicePrompt,
    ): GeckoResult<PromptResponse> = ask(
        prompt = prompt,
        toModel = { id, choice ->
            BrowserPrompt.Choice(
                id = id,
                title = choice.title.orEmpty(),
                choices = choice.choices.flatten(),
                isMultiple = choice.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE,
            )
        },
        toResponse = { choice, response ->
            (response as? BrowserPromptResponse.Selection)
                // Gecko throws when a single-choice menu is confirmed without exactly one row.
                ?.takeIf {
                    choice.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE || it.ids.size == 1
                }
                ?.let { choice.confirm(it.ids.toTypedArray()) }
        },
    )

    override fun onDateTimePrompt(
        session: GeckoSession,
        prompt: PromptDelegate.DateTimePrompt,
    ): GeckoResult<PromptResponse> = ask(
        prompt = prompt,
        toModel = { id, dateTime ->
            BrowserPrompt.DateTime(
                id = id,
                type = dateTime.type.toDateTimePromptType(),
                value = dateTime.defaultValue.orEmpty(),
                minValue = dateTime.minValue.orEmpty(),
                maxValue = dateTime.maxValue.orEmpty(),
            )
        },
        toResponse = { dateTime, response ->
            (response as? BrowserPromptResponse.Value)?.let { dateTime.confirm(it.value) }
        },
    )

    override fun onBeforeUnloadPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.BeforeUnloadPrompt,
    ): GeckoResult<PromptResponse> = ask(
        prompt = prompt,
        toModel = { id, _ -> BrowserPrompt.LeavePage(id) },
        toResponse = { leave, response ->
            // Closing the dialog without choosing must not discard what the user typed.
            leave.confirm(
                if (response == BrowserPromptResponse.Accepted) AllowOrDeny.ALLOW
                else AllowOrDeny.DENY
            )
        },
    )

    /**
     * Queues [prompt] and completes the returned result once, whoever ends the prompt first: the
     * user, the page, or the closing session.
     *
     * @param toModel Maps the current Gecko prompt to the model shown to the user.
     * @param toResponse Maps an answer to a Gecko response, or returns `null` to dismiss.
     */
    private fun <P : BasePrompt> ask(
        prompt: P,
        toModel: (Long, P) -> BrowserPrompt,
        toResponse: (P, BrowserPromptResponse) -> PromptResponse?,
    ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        var current = prompt
        val id = queue.enqueue(create = { id -> toModel(id, prompt) }) { response ->
            result.complete(toResponse(current, response) ?: current.dismiss())
        }
        prompt.delegate = object : PromptDelegate.PromptInstanceDelegate {
            override fun onPromptDismiss(prompt: BasePrompt) {
                queue.respond(id, BrowserPromptResponse.Dismissed)
            }

            override fun onPromptUpdate(prompt: BasePrompt) {
                if (!current.javaClass.isInstance(prompt)) return
                current = current.javaClass.cast(prompt) ?: return
                queue.update(toModel(id, current))
            }
        }
        return result
    }

    private fun PromptDelegate.AuthPrompt.hasFlag(flag: Int): Boolean =
        authOptions.flags and flag != 0

    private fun String?.hostOrEmpty(): String =
        runCatching { this?.let(::URI)?.host }.getOrNull().orEmpty()

    private fun Array<PromptDelegate.ChoicePrompt.Choice>.flatten(
        isGroupEnabled: Boolean = true,
    ): List<PromptChoice> = filterNot { it.separator }.flatMap { choice ->
        val children = choice.items
        val isEnabled = isGroupEnabled && !choice.disabled
        val row = PromptChoice(
            id = choice.id,
            label = choice.label,
            isSelected = choice.selected,
            isEnabled = isEnabled,
            isGroupLabel = children != null,
        )
        listOf(row) + children?.flatten(isEnabled).orEmpty()
    }

    private fun Int.toDateTimePromptType(): DateTimePromptType = when (this) {
        PromptDelegate.DateTimePrompt.Type.MONTH -> DateTimePromptType.MONTH
        PromptDelegate.DateTimePrompt.Type.WEEK -> DateTimePromptType.WEEK
        PromptDelegate.DateTimePrompt.Type.TIME -> DateTimePromptType.TIME
        PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> DateTimePromptType.DATE_TIME
        else -> DateTimePromptType.DATE
    }
}
