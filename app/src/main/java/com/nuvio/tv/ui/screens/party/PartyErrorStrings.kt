package com.nuvio.tv.ui.screens.party

import androidx.annotation.StringRes
import com.nuvio.tv.R
import com.nuvio.tv.core.party.PartyError

@get:StringRes
internal val PartyError.messageRes: Int
    get() = when (this) {
        PartyError.NotFound -> R.string.party_error_not_found
        PartyError.Full -> R.string.party_error_full
        PartyError.Removed -> R.string.party_error_removed
        PartyError.Ended -> R.string.party_error_ended
        PartyError.RateLimited -> R.string.party_error_rate_limited
        PartyError.SignInRequired -> R.string.party_sign_in_required
        PartyError.Unavailable -> R.string.party_unavailable
        PartyError.Network -> R.string.party_error_network
    }
