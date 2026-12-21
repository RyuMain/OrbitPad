package com.example.orbitpad.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.orbitpad.OrbitPadApp
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.ui.overview.OverviewViewModel

val OrbitViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer { AppViewModel(orbitContainer()) }
    initializer { OverviewViewModel(orbitContainer()) }
}

private fun CreationExtras.orbitContainer(): AppContainer =
    (checkNotNull(this[APPLICATION_KEY]) as OrbitPadApp).container
