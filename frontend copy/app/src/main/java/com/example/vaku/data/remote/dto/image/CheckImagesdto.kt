package com.example.vaku.data.remote.dto.image

/** POST /images/check  body: { "hashes": ["<sha256>", ...] } */
data class CheckImagesRequest(val hashes: List<String>)

/** Response: { "existing": ["<sha256>", ...] }  = the subset of the sent hashes the logged-in user already has. */
data class CheckImagesResponse(val existing: List<String> = emptyList())