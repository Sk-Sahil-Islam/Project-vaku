package com.example.vaku.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

data class SignupRequest(
    @SerializedName("username")
    val username: String,

    @SerializedName("password")
    val password: String
)