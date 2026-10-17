package com.example.vaku.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

data class UserRead(
    @SerializedName("username")
    val username: String,

    @SerializedName("id")
    val id: String
)