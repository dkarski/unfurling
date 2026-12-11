package dev.dkarski.unfurling.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Device-local introduction; never included in journal exchange or its undo copy. */
class FirstUse(private val read: () -> String? = { null }, private val persist: (String) -> Unit = {}) {
    var state by mutableStateOf(read() ?: "uninitialized")
        private set
    private fun set(value: String) { persist(value); state = value }
    fun initialize(count: Int) {
        if (state == "uninitialized" || (state == "new" && count > 0)) set(if (count == 0) "new" else "used")
        else if (state == "pending" && count > 1) set("dismissed")
    }
    fun added() {
        if (state == "new") set("pending") else if (state == "pending") set("dismissed")
    }
    fun dismiss() { set("dismissed") }
}
