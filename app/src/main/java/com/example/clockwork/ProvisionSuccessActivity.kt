package com.example.clockwork

import android.app.Activity
import android.os.Bundle

class ProvisionSuccessActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WorkAdminReceiver.finalizeWorkProfile(this)
        setResult(RESULT_OK)
        finish()
    }
}
