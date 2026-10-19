/*
 * Copyright (c) Qualcomm Technologies, Inc. and/or its subsidiaries.
 * SPDX-License-Identifier: BSD-3-Clause-Clear
 */
package com.android.contacts.activities.roundwatch

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.icu.text.MessageFormat
import android.net.Uri
import android.os.Bundle
import android.provider.Contacts
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.isGone
import androidx.lifecycle.ViewModelProvider
import com.android.contacts.R
import com.android.contacts.activities.ContactEditorActivity.INTENT_KEY_FINISH_ACTIVITY_ON_SAVE_COMPLETED
import com.android.contacts.activities.RequestPermissionsActivity
import com.android.contacts.editor.EditorIntents
import com.android.contacts.interactions.ContactDeletionInteraction
import com.android.contacts.model.ContactDetailViewModel
import com.android.contacts.model.EmailAddress
import com.android.contacts.model.Phone
import com.android.contacts.util.ImplicitIntentsUtil
import java.util.Locale

class RoundQuickContactActivity : AppCompatActivity() {

    private lateinit var viewModel: ContactDetailViewModel
    private lateinit var editActivityLauncher: ActivityResultLauncher<Intent>
    private lateinit var phoneLayout: LinearLayout
    private lateinit var emailLayout: LinearLayout
    private var pendingCallNumber: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_round_quick_contact)

        supportActionBar?.apply {
            setDisplayShowTitleEnabled(true)
            title = getString(R.string.watch_view_contact_title)
        }

        RequestPermissionsActivity.startPermissionActivityIfNeeded(this)

        viewModel = ViewModelProvider(this)[ContactDetailViewModel::class.java]
        processIntent(intent)

        val nameTextView = findViewById<TextView>(R.id.contact_name)
        phoneLayout = findViewById<LinearLayout>(R.id.content_type_phone_layout)
        emailLayout = findViewById<LinearLayout>(R.id.content_type_email_layout)
        val startIcon = findViewById<ImageView>(R.id.star_button)

        editActivityLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    val contactUri = result.data?.data
                    contactUri ?: return@registerForActivityResult
                    viewModel.updateContactUri(contactUri)
                } else {
                    Toast.makeText(this, R.string.contactSavedErrorToast, Toast.LENGTH_SHORT).show()
                }
            }

        viewModel.contactDetail.observe(this) { detail ->
            detail?.let {
                nameTextView.text = when {
                    it.firstName.isNotEmpty() && it.familyName.isNotEmpty() ->
                        "${it.firstName} ${it.familyName}"
                    it.firstName.isNotEmpty() -> it.firstName
                    it.familyName.isNotEmpty() -> it.familyName
                    it.phone.isNotEmpty() -> it.phone[0].number
                    it.email.isNotEmpty() -> it.email[0].address
                    else -> ""
                }
                addAllTypePhoneViews(it.phone)
                addAllTypeEmailViews(it.email)
                startIcon.visibility = if (detail.isStarred) View.VISIBLE else View.GONE
                adjustLayoutForNameView(nameTextView, startIcon)
                invalidateOptionsMenu()
            }
        }
        viewModel.toggleCompleted.observe(this) { it ->
            Toast.makeText(
                this, if (it) R.string.description_action_menu_add_star
                else R.string.description_action_menu_remove_star, Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        processIntent(intent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (checkSelfPermission(Manifest.permission.CALL_PHONE)
            == PackageManager.PERMISSION_GRANTED) {
            pendingCallNumber?.let {
                makeCall(it)
            }
        } else {
            Toast.makeText(this, R.string.permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.round_quick_contact_menu, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu?): Boolean {
        val isStar = viewModel.contactDetail.value?.isStarred == true
        val starItem = menu?.findItem(R.id.star_action)
        starItem?.title = if (isStar) getString(R.string.menu_removeStar)
        else getString(R.string.menu_addStar)

        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.edit_action -> startEditActivityForResult()
            R.id.delete_action -> startDeleteActivity()
            R.id.star_action -> viewModel.toggleStar()
            R.id.share_action -> shareContact()
        }
        return true
    }

    private fun addAllTypePhoneViews(phones: List<Phone>) {
        phoneLayout.removeAllViews()
        phones.forEach {
            addPhoneView(it)
        }

    }

    private fun addPhoneView(phone: Phone) {
        val contentView = layoutInflater.inflate(R.layout.phone_content, phoneLayout, false)
        val numberTextView = contentView.findViewById<TextView>(R.id.number)
        val typeTextView = contentView.findViewById<TextView>(R.id.type)
        val messageButton = contentView.findViewById<ImageView>(R.id.message)
        numberTextView.text = phone.number
        typeTextView.text = phone.type
        val normalizedNumber = PhoneNumberUtils.normalizeNumber(phone.number)
        contentView.setOnClickListener {
            makeCall(normalizedNumber)
        }
        messageButton.setOnClickListener {
            sendMessage(normalizedNumber)
        }

        phoneLayout.addView(contentView)
    }

    private fun addAllTypeEmailViews(emails: List<EmailAddress>) {
        emailLayout.removeAllViews()
        emails.forEach {
            val contentView = layoutInflater.inflate(R.layout.email_content, emailLayout, false)
            contentView.findViewById<TextView>(R.id.address).text = it.address
            contentView.findViewById<TextView>(R.id.type).text = it.type
            emailLayout.addView(contentView)
        }
    }

    private fun startEditActivityForResult() {
        var lookupUri = intent.data
        lookupUri ?: return
        val intent = EditorIntents.createEditContactIntent(this, lookupUri, null, -1)
        intent.putExtra(INTENT_KEY_FINISH_ACTIVITY_ON_SAVE_COMPLETED, true)
        editActivityLauncher.launch(intent)
    }

    private fun startDeleteActivity() {
        var lookupUri = intent.data
        lookupUri?: return
        ContactDeletionInteraction.start(this, lookupUri, true)
    }

    private fun processIntent(intent: Intent) {
        var lookupUri = intent.data
        if (lookupUri != null && LEGACY_AUTHORITY == lookupUri.authority) {
            val rawContactId = ContentUris.parseId(lookupUri)
            lookupUri = ContactsContract.RawContacts.getContactLookupUri(
                contentResolver, ContentUris.withAppendedId(
                    ContactsContract.RawContacts.CONTENT_URI, rawContactId
                )
            )
        }
        lookupUri ?: run {
            Log.e(TAG, "processIntent: no uri found")
            finish()
            return
        }
        viewModel.updateContactUri(lookupUri)
    }

    private fun shareContact() {
        val lookupKey: String? = viewModel.contactDetail.value?.lookupKey
        val shareUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookupKey)
        val intent = Intent(Intent.ACTION_SEND)
        intent.setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE)
        intent.putExtra(Intent.EXTRA_STREAM, shareUri)

        // Launch chooser to share contact via
        val msgFormat = MessageFormat(
            getResources().getString(R.string.title_share_via), Locale.getDefault()
        )
        val arguments: MutableMap<String?, Any?> = HashMap<String?, Any?>()
        arguments.put("count", 1)
        val chooseTitle: CharSequence = msgFormat.format(arguments)
        val chooseIntent = Intent.createChooser(intent, chooseTitle)

        try {
            ImplicitIntentsUtil.startActivityOutsideApp(this, chooseIntent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.missing_app, Toast.LENGTH_SHORT)
                .show()
            Log.e(TAG, "shareContact: no app found", e)
        }
    }

    private fun makeCall(number: String) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE)
            == PackageManager.PERMISSION_GRANTED) {
            pendingCallNumber = null
            if (number.isNotEmpty() && PhoneNumberUtils.isGlobalPhoneNumber(number)) {
                val intent = Intent(Intent.ACTION_CALL)
                intent.setData(("tel:$number").toUri())
                startActivity(intent)
            } else {
                Toast.makeText(this, R.string.invalid_number, Toast.LENGTH_SHORT).show()
            }
        } else {
            pendingCallNumber = number
            // Request the permission
            requestPermissions(
                arrayOf(Manifest.permission.CALL_PHONE),
                CALL_PERMISSION_REQUEST_CODE
            )
        }
    }

    private fun sendMessage(number: String) {
        if (number.isNotEmpty() && PhoneNumberUtils.isGlobalPhoneNumber(number)) {
            val messageIntent = Intent(Intent.ACTION_VIEW, ("sms:$number").toUri())
            try {
                startActivity(messageIntent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(
                    this,
                    R.string.missing_app,
                    Toast.LENGTH_SHORT
                ).show()
                Log.e(TAG, "sendMessage: no app found", e)
            }
        } else {
            Toast.makeText(this, R.string.invalid_number, Toast.LENGTH_SHORT).show()
        }

    }

    private fun adjustLayoutForNameView(nameTextView: TextView, startIcon: ImageView) {
        val params = nameTextView.layoutParams as RelativeLayout.LayoutParams
                if (startIcon.isGone) {
                    params.removeRule(RelativeLayout.ALIGN_PARENT_START)
                    params.removeRule(RelativeLayout.START_OF)
                    params.addRule(RelativeLayout.CENTER_HORIZONTAL)
                } else {
                    params.removeRule(RelativeLayout.CENTER_HORIZONTAL)
                    params.addRule(RelativeLayout.ALIGN_PARENT_START)
                    params.addRule(RelativeLayout.START_OF, R.id.star_button)
                }
                nameTextView.layoutParams = params
    }

    companion object {
        private const val LEGACY_AUTHORITY = Contacts.AUTHORITY
        private const val TAG = "RoundQuickContactActivity"
        private const val CALL_PERMISSION_REQUEST_CODE = 101
    }
}
