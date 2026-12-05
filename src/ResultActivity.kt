package com.example.ekranocr

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class ResultActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initial = intent.getStringExtra(TEXT).orEmpty()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    var text by rememberSaveable { mutableStateOf(initial) }
                    Column(
                        Modifier.safeDrawingPadding().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().weight(1f))
                        Button({ copy(text) }, Modifier.fillMaxWidth()) { Text("Göçür") }
                        OutlinedButton({ finish() }, Modifier.fillMaxWidth()) { Text("Ýap") }
                    }
                }
            }
        }
    }

    private fun copy(text: String) {
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("OCR", text))
        Toast.makeText(this, "Göçürildi", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val TEXT = "text"
    }
}
