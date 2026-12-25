package com.imjeex.masar

import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** What the app still had on its hands stops first, then its data closes: otherwise the next test is blamed for it. */
fun App.end() { runBlocking { withTimeoutOrNull(3000) { scope.coroutineContext[Job]!!.cancelAndJoin() } }; db.close() }
