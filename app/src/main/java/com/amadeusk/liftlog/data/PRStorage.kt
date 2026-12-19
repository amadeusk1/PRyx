package com.amadeusk.liftlog.data

import android.content.Context

/** File name is part of the on-device format; never change it. */
const val PR_FILE_NAME = "prs.txt"

fun prStore(context: Context): RecordStore<PR> = RecordStore(
    files = AtomicTextFiles(context.filesDir),
    name = PR_FILE_NAME,
    parse = LogFormat::parsePrs,
    serialize = LogFormat::serializePrs
)
