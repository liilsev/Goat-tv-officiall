package com.example

/** An installed website: its own window and recent-apps card, with no browser bar. */
class WebAppActivity : LinkTabActivity() {
    override val standalone = true
}
