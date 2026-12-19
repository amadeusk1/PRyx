package com.amadeusk.liftlog.data

import android.content.Context

/** File name is part of the on-device format; never change it. */
const val BODY_WEIGHT_FILE_NAME = "bodyweight.txt"

fun bodyWeightStore(context: Context): RecordStore<BodyWeightEntry> = RecordStore(
    files = AtomicTextFiles(context.filesDir),
    name = BODY_WEIGHT_FILE_NAME,
    parse = LogFormat::parseBodyWeights,
    serialize = LogFormat::serializeBodyWeights
)
