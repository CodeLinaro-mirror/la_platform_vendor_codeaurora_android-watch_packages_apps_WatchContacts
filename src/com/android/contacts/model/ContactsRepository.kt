/*
 * Copyright (c) Qualcomm Technologies, Inc. and/or its subsidiaries.
 * SPDX-License-Identifier: BSD-3-Clause-Clear
 */
package com.android.contacts.model

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract

class ContactsRepository(
    private val context: Context,
) {

    private val detailProjection = arrayOf(
        ContactsContract.Data.CONTACT_ID,
        ContactsContract.Contacts.LOOKUP_KEY,
        ContactsContract.Data.MIMETYPE,
        ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
        ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.TYPE,
        ContactsContract.CommonDataKinds.Phone.LABEL,
        ContactsContract.Contacts.STARRED
    )
    val detailSelection =
        "${ContactsContract.Data.MIMETYPE} = ? OR ${ContactsContract.Data.MIMETYPE} = ? " +
                "OR ${ContactsContract.Data.MIMETYPE} = ?"
    val detailSelectionArgs = arrayOf(
        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
    )

    fun getContactDetail(lookupUri: Uri?): ContactDetail? {
        var cursor: Cursor? = null
        lookupUri?.let {
            val dataUri = Uri.withAppendedPath(it, ContactsContract.Contacts.Data.CONTENT_DIRECTORY)
            cursor = context.contentResolver.query(
                dataUri, detailProjection, detailSelection, detailSelectionArgs, null
            )
        }

        if (cursor == null || cursor.count == 0) {
            return null
        }
        cursor.use {
            it.moveToFirst()
            val id = it.getLong(it.getColumnIndexOrThrow(ContactsContract.Data.CONTACT_ID))
            val lookupKey =
                it.getString(it.getColumnIndexOrThrow(ContactsContract.Contacts.LOOKUP_KEY))
            val isStarred =
                it.getInt(it.getColumnIndexOrThrow(ContactsContract.Contacts.STARRED)) == 1
            var firstName = ""
            var familyName = ""
            val phoneContent = mutableListOf<Phone>()
            val emailContent = mutableListOf<EmailAddress>()
            it.moveToPosition(-1)
            while (it.moveToNext()) {
                val mimeType =
                    it.getString(it.getColumnIndexOrThrow(ContactsContract.Data.MIMETYPE))

                when (mimeType) {
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                        firstName =
                            it.getString(
                                it.getColumnIndexOrThrow(
                                    ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME
                                )
                            ) ?: ""
                        familyName =
                            it.getString(
                                it.getColumnIndexOrThrow(
                                    ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME
                                )
                            ) ?: ""
                    }

                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                        val number =
                            it.getString(
                                it.getColumnIndexOrThrow(
                                    ContactsContract.CommonDataKinds.Phone.NUMBER
                                )
                            )
                        val type =
                            it.getInt(
                                it.getColumnIndexOrThrow(
                                    ContactsContract.CommonDataKinds.Phone.TYPE
                                )
                            )
                        val label =
                            it.getString(
                                it.getColumnIndexOrThrow(
                                    ContactsContract.CommonDataKinds.Phone.LABEL
                                )
                            )

                        if (!number.isNullOrEmpty()) {
                            var typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                                context.resources, type, label
                            ).toString()
                            phoneContent.add(Phone(typeLabel, number))
                        }
                    }

                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                        val address =
                            it.getString(
                                it.getColumnIndexOrThrow(
                                    ContactsContract.CommonDataKinds.Email.ADDRESS
                                )
                            )
                        val type =
                            it.getInt(
                                it.getColumnIndexOrThrow(
                                    ContactsContract.CommonDataKinds.Email.TYPE
                                )
                            )
                        val label =
                            it.getString(
                                it.getColumnIndexOrThrow(
                                    ContactsContract.CommonDataKinds.Email.LABEL
                                )
                            )

                        if (!address.isNullOrEmpty()) {
                            val typeLabel = ContactsContract.CommonDataKinds.Email.getTypeLabel(
                                context.resources, type, label
                            ).toString()
                            emailContent.add(EmailAddress(typeLabel, address))
                        }
                    }
                }
            }

            return ContactDetail(
                id, lookupKey, firstName, familyName, phoneContent, emailContent, isStarred
            )
        }
    }

    fun setContactStarred(contactUri: Uri?, value: Boolean) {
        contactUri?.let {
            val values = ContentValues(1)
            values.put(ContactsContract.Contacts.STARRED, value)
            context.contentResolver.update(it, values, null, null)
        }

    }

}
