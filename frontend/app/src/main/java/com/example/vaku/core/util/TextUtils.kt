package com.example.vaku.core.util

/** "1 photo", "3 photos", "1,204 photos": the count with thousands separators, and the word made plural by adding an "s". */
fun plural(n: Int, word: String) = "%,d $word${if (n == 1) "" else "s"}".format(n)
