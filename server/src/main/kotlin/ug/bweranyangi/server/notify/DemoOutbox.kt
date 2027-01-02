package ug.bweranyangi.server.notify

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlinx.serialization.Serializable

/**
 * Demo mode only: every SMS and email the system would send is kept here and shown on the
 * demo phone / inbox page (/demo/messages), so the flow can be presented without an SMS account
 * or a mail server. Nothing leaves the computer.
 */
object DemoOutbox {
    @Serializable
    data class Message(
        val seq: Long,
        /** "sms" or "email" */
        val channel: String,
        val to: String,
        val toName: String,
        val subject: String? = null,
        val body: String,
        val at: String,
        /** "Application received" / "Admission and commitment fee" */
        val kind: String,
        val reference: String,
        /** Emails: the laid-out email as the parent's mail app shows it (served at /demo/messages/email/{seq}) */
        @kotlinx.serialization.Transient val html: String? = null,
        /** A real copy was also sent (to a training participant); [realError] when the provider refused it */
        val real: Boolean = false,
        val realError: String? = null,
    )

    private const val MAX = 500
    private val seq = AtomicLong(0)
    private val messages = CopyOnWriteArrayList<Message>()

    fun add(
        channel: String, to: String, toName: String, subject: String?, body: String, at: String, kind: String, reference: String,
        html: String? = null, real: Boolean = false, realError: String? = null,
    ) {
        messages += Message(seq.incrementAndGet(), channel, to, toName, subject, body, at, kind, reference, html, real, realError)
        while (messages.size > MAX) messages.removeAt(0)
    }

    /** Newest last; [after] returns only messages newer than that sequence number */
    fun list(after: Long = 0): List<Message> = messages.filter { it.seq > after }

    fun find(seq: Long): Message? = messages.firstOrNull { it.seq == seq }

    fun clear() = messages.clear()
}
