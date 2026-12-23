package com.example.vaku.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

data class DeleteAccountRequest(
    @SerializedName("password") val password: String,
)