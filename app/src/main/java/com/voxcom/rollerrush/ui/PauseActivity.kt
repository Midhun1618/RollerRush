package com.voxcom.rollerrush.ui

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.TextView
import com.voxcom.rollerrush.R

class PauseActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_pause)

        findViewById<TextView>(R.id.btnResume).setOnClickListener {
            setResult(RESULT_RESUME)
            finish()
        }

        findViewById<TextView>(R.id.btnRestart).setOnClickListener {
            setResult(RESULT_RESTART)
            finish()
        }

        findViewById<TextView>(R.id.btnHome).setOnClickListener {
            setResult(RESULT_HOME)
            finish()
        }

        // Allow the player to resume using the back button.
        findViewById<View>(R.id.pausePanel)
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onBackPressed() {
        setResult(RESULT_RESUME)
        finish()
    }

    companion object {
        const val RESULT_RESUME = Activity.RESULT_FIRST_USER
        const val RESULT_RESTART = Activity.RESULT_FIRST_USER + 1
        const val RESULT_HOME = Activity.RESULT_FIRST_USER + 2
    }
}
