package com.appwork.mandisamiti.ui.deal

import app.cash.turbine.test
import com.appwork.mandisamiti.data.repository.OfflineFirstDealRepository
import com.appwork.mandisamiti.data.repository.OfflineFirstPartyRepository
import com.appwork.mandisamiti.data.repository.OfflineFirstShopProfileRepository
import com.appwork.mandisamiti.database.createTestDatabase
import com.appwork.mandisamiti.domain.model.Deal
import com.appwork.mandisamiti.domain.model.DealStatus
import com.appwork.mandisamiti.domain.model.Party
import com.appwork.mandisamiti.domain.model.PartyType
import com.appwork.mandisamiti.domain.model.ShopProfile
import com.appwork.mandisamiti.platform.SoundboxTtsManager
import com.appwork.mandisamiti.ui.components.KeypadAction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DealEntryViewModelTest {

    @Test
    fun testTwoStageDealCalculationAndKeypadEntry() = runTest {
        val database = createTestDatabase()
        val shopRepo = OfflineFirstShopProfileRepository(database)
        val partyRepo = OfflineFirstPartyRepository(database)
        val dealRepo = OfflineFirstDealRepository(database)
        val ttsManager = SoundboxTtsManager()

        val shopId = "shop-1"
        shopRepo.saveShopProfile(
            ShopProfile(
                id = shopId,
                shopName = "श्री गणेश ट्रेडिंग",
                ownerName = "लाला जी",
                mandiName = "मथुरा मंडी",
                phoneNumber = "9837000000",
                pinHash = "1234",
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )

        val farmer = Party(
            id = "farmer-1",
            shopId = shopId,
            name = "रामवीर सिंह",
            village = "राया",
            partyType = PartyType.FARMER,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        partyRepo.saveParty(farmer)

        val buyer = Party(
            id = "buyer-1",
            shopId = shopId,
            name = "अग्रवाल ट्रेडर्स",
            village = "मथुरा",
            partyType = PartyType.BUYER,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        partyRepo.saveParty(buyer)

        val viewModel = DealEntryViewModel(
            shopId = shopId,
            existingDealId = null,
            dealRepository = dealRepo,
            partyRepository = partyRepo,
            shopProfileRepository = shopRepo,
            ttsManager = ttsManager,
            viewModelScope = backgroundScope
        )

        // Select farmer & buyer
        viewModel.onSelectFarmer(farmer)
        viewModel.onSelectBuyer(buyer)

        // Enter Gross Weight: 18.40 Quintals via keypad
        viewModel.onFocusField(ActiveInputField.GROSS_WEIGHT)
        viewModel.onKeypadAction(KeypadAction.DIGIT_1)
        viewModel.onKeypadAction(KeypadAction.DIGIT_8)
        viewModel.onKeypadAction(KeypadAction.DECIMAL)
        viewModel.onKeypadAction(KeypadAction.DIGIT_4)
        viewModel.onKeypadAction(KeypadAction.DIGIT_0)

        // Enter Bags Count: 35
        viewModel.onFocusField(ActiveInputField.BAGS_COUNT)
        viewModel.onKeypadAction(KeypadAction.DIGIT_3)
        viewModel.onKeypadAction(KeypadAction.DIGIT_5)

        // Switch to Stage 2 (Settlement)
        viewModel.toggleSettlementStage(true)

        // Enter Rate: 2450 Rs/Quintal
        viewModel.onFocusField(ActiveInputField.RATE_PER_QUINTAL)
        viewModel.onKeypadAction(KeypadAction.DIGIT_2)
        viewModel.onKeypadAction(KeypadAction.DIGIT_4)
        viewModel.onKeypadAction(KeypadAction.DIGIT_5)
        viewModel.onKeypadAction(KeypadAction.DIGIT_0)

        val state = viewModel.uiState.value
        assertEquals("18.05", state.netWeightQuintals) // 18.40 - 0.35 = 18.05 Q
        assertTrue(state.netFarmerPayablePaisa > 0L)

        // Save Deal & verify Event
        viewModel.events.test {
            viewModel.saveDeal()
            val event = awaitItem()
            assertTrue(event is DealEntryEvent.DealSavedSuccess)
            assertEquals(DealStatus.SETTLED, (event as DealEntryEvent.DealSavedSuccess).deal.dealStatus)
            assertTrue((event as DealEntryEvent.DealSavedSuccess).ttsSpeechText.contains("रामवीर सिंह"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun testAddNewPartyFromDealEntryViewModel() = runTest {
        val database = createTestDatabase()
        val shopRepo = OfflineFirstShopProfileRepository(database)
        val partyRepo = OfflineFirstPartyRepository(database)
        val dealRepo = OfflineFirstDealRepository(database)
        val ttsManager = SoundboxTtsManager()

        val shopId = "shop-deal-entry-add"
        shopRepo.saveShopProfile(
            ShopProfile(
                id = shopId,
                shopName = "श्री गणेश ट्रेडिंग",
                ownerName = "लाला जी",
                mandiName = "मथुरा मंडी",
                phoneNumber = "9837000000",
                pinHash = "1234",
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )

        val viewModel = DealEntryViewModel(
            shopId = shopId,
            existingDealId = null,
            dealRepository = dealRepo,
            partyRepository = partyRepo,
            shopProfileRepository = shopRepo,
            ttsManager = ttsManager,
            viewModelScope = backgroundScope
        )

        viewModel.addNewParty(
            name = "दयाराम चौधरी",
            phone = "9837554433",
            village = "छाता",
            partyType = PartyType.FARMER,
            monthlyInterestRate = 1.5
        )

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.selectedFarmer?.name != "दयाराम चौधरी") {
                state = awaitItem()
            }
            assertEquals("दयाराम चौधरी", state.selectedFarmer?.name)
            assertEquals("छाता", state.selectedFarmer?.village)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun editingExistingDealLoadsItsDeductionsAndPreservesCommodityWhenSaved() = runTest {
        val database = createTestDatabase()
        val shopRepo = OfflineFirstShopProfileRepository(database)
        val partyRepo = OfflineFirstPartyRepository(database)
        val dealRepo = OfflineFirstDealRepository(database)
        val ttsManager = SoundboxTtsManager()
        val shopId = "shop-edit-deal"
        val farmer = Party(
            id = "farmer-edit-deal",
            shopId = shopId,
            name = "किसान",
            partyType = PartyType.FARMER,
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
        shopRepo.saveShopProfile(
            ShopProfile(
                id = shopId,
                shopName = "श्री गणेश ट्रेडिंग",
                ownerName = "लाला जी",
                mandiName = "मथुरा मंडी",
                phoneNumber = "9837000000",
                pinHash = "1234",
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
        )
        partyRepo.saveParty(farmer)
        dealRepo.saveDeal(
            Deal(
                id = "deal-edit-existing",
                shopId = shopId,
                farmerId = farmer.id,
                commodityId = "comm_gram",
                dealStatus = DealStatus.SETTLED,
                dealDate = 1_000L,
                bagsCount = 10,
                grossWeightGrams = 1_000_000L,
                cutWeightGrams = 0L,
                netWeightGrams = 1_000_000L,
                ratePaisaPerUnit = 250_000L,
                grossAmountPaisa = 2_500_000L,
                farmerCommissionPaisa = 50_000L,
                buyerCommissionPaisa = 37_500L,
                labourChargePaisa = 30_000L,
                weighingChargePaisa = 15_000L,
                otherDeductionsPaisa = 12_000L,
                netFarmerPayablePaisa = 2_393_000L,
                netBuyerReceivablePaisa = 2_537_500L,
                receiptPhotoUri = "photo://original-slip",
                voiceNoteUri = "voice://original-deal",
                remarks = "original deal note",
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
        )

        val viewModel = DealEntryViewModel(
            shopId = shopId,
            existingDealId = "deal-edit-existing",
            dealRepository = dealRepo,
            partyRepository = partyRepo,
            shopProfileRepository = shopRepo,
            ttsManager = ttsManager,
            viewModelScope = backgroundScope
        )

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.existingDeal == null || state.selectedFarmer == null) state = awaitItem()
            assertEquals("300", state.labourChargesText)
            assertEquals("2.0", state.commissionPercentText)

            viewModel.events.test {
                viewModel.saveDeal()
                val savedEvent = awaitItem() as DealEntryEvent.DealSavedSuccess
                assertEquals("comm_gram", savedEvent.deal.commodityId)
                assertEquals(50_000L, savedEvent.deal.farmerCommissionPaisa)
                assertEquals(37_500L, savedEvent.deal.buyerCommissionPaisa)
                assertEquals(30_000L, savedEvent.deal.labourChargePaisa)
                assertEquals(15_000L, savedEvent.deal.weighingChargePaisa)
                assertEquals(12_000L, savedEvent.deal.otherDeductionsPaisa)
                assertEquals(2_393_000L, savedEvent.deal.netFarmerPayablePaisa)
                assertEquals(2_537_500L, savedEvent.deal.netBuyerReceivablePaisa)
                assertEquals("photo://original-slip", savedEvent.deal.receiptPhotoUri)
                assertEquals("voice://original-deal", savedEvent.deal.voiceNoteUri)
                assertEquals("original deal note", savedEvent.deal.remarks)
                assertEquals(1_000L, savedEvent.deal.dealDate)
                assertEquals(1_000L, savedEvent.deal.createdAt)
                cancelAndIgnoreRemainingEvents()
            }
            cancelAndIgnoreRemainingEvents()
        }
    }
}

