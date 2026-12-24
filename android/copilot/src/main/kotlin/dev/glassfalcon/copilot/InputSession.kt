// SPDX-License-Identifier: GPL-3.0-or-later
package dev.glassfalcon.copilot

/** Main-thread-only gate: a final callback is single-use, cancellation invalidates late callbacks. */
class InputSession {
    private var serial = 0L
    private var pending: Long? = null
    fun begin(): Long = (++serial).also { pending = it }
    fun active(id: Long): Boolean = pending == id
    fun finish(id: Long): Boolean = active(id).also { if (it) pending = null }
    fun cancel() { pending = null }
}
