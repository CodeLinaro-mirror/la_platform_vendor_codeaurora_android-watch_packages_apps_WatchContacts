/*
 * Copyright (c) Qualcomm Technologies, Inc. and/or its subsidiaries.
 * SPDX-License-Identifier: BSD-3-Clause-Clear
 */
package com.android.contacts.model

data class ContactDetail(
    val id: Long,
    val lookupKey: String,
    val firstName: String,
    val familyName: String,
    val phone: List<Phone>,
    val email: List<EmailAddress>,
    val isStarred: Boolean
)

data class Phone(
    val type: String,
    val number: String
)

data class EmailAddress(
    val type: String,
    val address: String
)
