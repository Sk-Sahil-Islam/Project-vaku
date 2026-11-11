package com.example.vaku.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

data class UserRead(
    @SerializedName("email")
    val email: String,

    @SerializedName("id")
    val id: String
)