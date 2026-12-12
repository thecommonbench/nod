package app.nod.call

import android.app.Activity
import android.os.Bundle
import app.nod.app

class PostCallActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.card.hide()
        finish()
    }
}
