/*
 * Copyright (c) Qualcomm Technologies, Inc. and/or its subsidiaries.
 * SPDX-License-Identifier: BSD-3-Clause-Clear
 */
package com.android.contacts.model

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ContactDetailViewModel(application: Application) : AndroidViewModel(application) {

    private var contactUri: Uri? = null

    val repository = ContactsRepository(application)

    private val contactDetailFlow = MutableStateFlow<ContactDetail?>(null)
    val contactDetail = contactDetailFlow.asLiveData()

    private var toggleStarJob: Job? = null
    private val _toggleCompleted = MutableLiveData<Boolean>()
    val toggleCompleted : LiveData<Boolean> = _toggleCompleted

    fun updateContactUri(uri: Uri) {
        contactUri = uri
        loadContactDetail()
    }

    fun toggleStar() {
        if(toggleStarJob?.isActive == true) {
            return
        }
        toggleStarJob = viewModelScope.launch {
            val isStarred = contactDetail.value?.isStarred == true
            val contactDetail = withContext(Dispatchers.IO) {
                repository.setContactStarred(contactUri, !isStarred)
                repository.getContactDetail(contactUri)
            }
            contactDetailFlow.value = contactDetail
            _toggleCompleted.postValue(contactDetail?.isStarred)
        }
    }

    private fun loadContactDetail() {
        viewModelScope.launch {
            val contactDetail = withContext(Dispatchers.IO){
                repository.getContactDetail(contactUri)
            }
            contactDetailFlow.value = contactDetail
        }
    }

}
