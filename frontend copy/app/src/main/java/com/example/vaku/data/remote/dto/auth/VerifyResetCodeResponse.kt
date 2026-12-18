package com.example.vaku.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

data class VerifyResetCodeResponse(
    @SerializedName("reset_token")
    val resetToken: String
)