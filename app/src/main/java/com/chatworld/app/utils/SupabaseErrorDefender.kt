package com.chatworld.app.utils

import android.util.Log

/**
 * Defends all Supabase errors from reaching the UI.
 * Wraps any operation in a safe Result, logs internally, and surfaces a
 * user-friendly message when needed.
 */
object SupabaseErrorDefender {

    private const val TAG = "SupabaseDefender"

    data class SafeResult<T>(
        val value: T?,
        val ok: Boolean,
        val userMessage: String = ""
    )

    /** Execute a suspending lambda safely — never lets an exception escape */
    suspend fun <T> guard(
        tag: String = TAG,
        fallback: T? = null,
        block: suspend () -> T
    ): SafeResult<T> = try {
        SafeResult(value = block(), ok = true)
    } catch (e: Exception) {
        val friendly = toUserMessage(e)
        Log.e(tag, "Supabase error: ${e.javaClass.simpleName} — ${e.message}", e)
        SafeResult(value = fallback, ok = false, userMessage = friendly)
    }

    /** Wrap a Result<T> — if it's a failure, log it and return a friendly message */
    fun <T> defend(result: Result<T>, tag: String = TAG): SafeResult<T> {
        return if (result.isSuccess) {
            SafeResult(value = result.getOrNull(), ok = true)
        } else {
            val e = result.exceptionOrNull()
            val friendly = toUserMessage(e)
            Log.e(tag, "Supabase failure: ${e?.javaClass?.simpleName} — ${e?.message}", e)
            SafeResult(value = null, ok = false, userMessage = friendly)
        }
    }

    /** Maps known exception types to clean user messages */
    private fun toUserMessage(e: Throwable?): String = when {
        e == null -> "An unknown error occurred"
        e is NoConnectivityException -> "No internet connection. Please check your network."
        e.message?.contains("JWT", ignoreCase = true) == true -> "Your session has expired. Please sign in again."
        e.message?.contains("Row Level Security", ignoreCase = true) == true -> "You don't have permission for this action."
        e.message?.contains("duplicate key", ignoreCase = true) == true -> "This item already exists."
        e.message?.contains("violates check constraint", ignoreCase = true) == true -> "Invalid input value."
        e.message?.contains("not found", ignoreCase = true) == true -> "The requested item could not be found."
        e.message?.contains("timeout", ignoreCase = true) == true -> "Request timed out. Please try again."
        e.message?.contains("network", ignoreCase = true) == true -> "Network error. Please check your connection."
        e.message?.contains("serialization", ignoreCase = true) == true -> "Data format error. Please update the app."
        e.message?.contains("StorageException", ignoreCase = true) == true -> "File upload failed. Please try again."
        e.message?.contains("413", ignoreCase = true) == true -> "File is too large. Maximum size is 50MB."
        e.message?.contains("401", ignoreCase = true) == true -> "Authentication required. Please sign in."
        e.message?.contains("403", ignoreCase = true) == true -> "You don't have permission for this action."
        e.message?.contains("404", ignoreCase = true) == true -> "Content not found."
        e.message?.contains("500", ignoreCase = true) == true -> "Server error. Please try again later."
        e.message?.contains("Invalid invite", ignoreCase = true) == true -> "This invite link is invalid or expired."
        else -> "Something went wrong. Please try again."
    }
}

class NoConnectivityException : Exception("No internet connection")
