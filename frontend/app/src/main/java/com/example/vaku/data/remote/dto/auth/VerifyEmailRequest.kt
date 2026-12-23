package com.example.vaku.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

data class VerifyEmailRequest(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
    @SerializedName("code") val code: String,
)

data class ResendVerificationRequest(
    @SerializedName("email") val email: String,
)
