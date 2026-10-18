package com.example.vaku.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

data class LogoutResponse(
    @SerializedName("detail")
    val detail: String
)