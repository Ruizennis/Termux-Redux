package com.termux.redux

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.EditText
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference

class ReduxDialogActivity : Activity() {
    companion object {
        @Volatile var latch: CountDownLatch? = null
        val result = AtomicReference("")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("mode") ?: "text"
        val title = intent.getStringExtra("title") ?: "Redux"
        val hint = intent.getStringExtra("hint") ?: ""
        result.set("")

        if (mode == "confirm") {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(hint)
                .setPositiveButton("Yes") { _, _ -> finishWith("yes") }
                .setNegativeButton("No") { _, _ -> finishWith("no") }
                .setOnCancelListener { finishWith("") }
                .show()
        } else {
            val input = EditText(this).apply { this.hint = hint }
            AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("OK") { _, _ -> finishWith(input.text?.toString() ?: "") }
                .setNegativeButton("Cancel") { _, _ -> finishWith("") }
                .setOnCancelListener { finishWith("") }
                .show()
        }
    }

    private fun finishWith(value: String) {
        result.set(value)
        latch?.countDown()
        finish()
    }

    override fun onDestroy() {
        latch?.countDown()
        super.onDestroy()
    }
}
