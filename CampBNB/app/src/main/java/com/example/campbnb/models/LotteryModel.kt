package com.example.campbnb.models

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf

class LotteryModel : ObservableModel<LotteryModel>() {

    private val lotteries = mutableStateOf<List<Lottery>>(emptyList())
    private val message = mutableStateOf("")

    private val currentLottery = mutableStateOf<Lottery?>(null)
    private val isOnWaitlist = mutableStateOf(false)
    private val waitlistPosition = mutableIntStateOf(0)

    val lotteryList: List<Lottery>
        get() = lotteries.value

    val statusMessage: String
        get() = message.value

    val entrantLottery: Lottery?
        get() = currentLottery.value

    val entrantIsOnWaitlist: Boolean
        get() = isOnWaitlist.value

    val entrantPosition: Int
        get() = waitlistPosition.intValue

    private val listFailure = mutableStateOf("")

    val listReadFailure: String
        get() = listFailure.value

    fun setLotteries(list: List<Lottery>) {
        lotteries.value = list
        // A list that arrived answers the reason an earlier read gave for not arriving.
        listFailure.value = ""
    }

    /** Records why the owner's list could not be read, so the list screen can say so. */
    fun setListReadFailure(reason: String) {
        listFailure.value = reason
    }

    fun setStatusMessage(msg: String) {
        message.value = msg
    }

    fun setEntrantStatus(
        lottery: Lottery?,
        onWaitlist: Boolean,
        position: Int
    ) {
        currentLottery.value = lottery
        isOnWaitlist.value = onWaitlist
        waitlistPosition.intValue = position

        // notifyViews() if you still use observer updates
    }
}