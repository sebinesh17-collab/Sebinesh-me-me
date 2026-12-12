package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.security.configureAppCheck
import com.example.ui.StudioApp
import com.example.ui.StudioViewModel

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or AI calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: StudioViewModel = viewModel()
            StudioApp(viewModel = viewModel)
        }
    }
}
