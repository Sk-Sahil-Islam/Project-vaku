package com.example.vaku.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

data class VerifyResetCodeRequest(
    @SerializedName("email")
    val email: String,

    @SerializedName("code")
    val code: String
)