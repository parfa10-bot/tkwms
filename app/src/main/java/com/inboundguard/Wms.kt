package com.inboundguard

/**
 * Everything the guard knows about the WMS app lives here.
 * Values were read from WMS app version 1.1.29 (package com.ss.android.pda).
 * If a future WMS update renames a screen or button, adjust it here and rebuild.
 */
object Wms {
    const val PKG = "com.ss.android.pda"
    private const val ID = "$PKG:id/"

    /** Screen where the quantity is typed and confirmed. */
    const val QTY_SCREEN =
        "com.ss.android.sky.wms.inbound.entry.confirmreceipt.ConfirmReceiptActivity"

    /** The Confirm button on the quantity screen (label: Confirm / Bestätigen / 确认收货). */
    val CONFIRM_BUTTON_IDS = listOf(ID + "quality_input_confirm")

    /** The quantity field on the quantity screen. */
    val QTY_FIELD_IDS = listOf(ID + "quantity_input_number")

    /** Item and container information shown on the quantity screen (read for display only). */
    const val GOODS_ID = ID + "goods_card_layout"
    val CONTAINER_IDS = listOf(
        ID + "container_goods_information_layout",
        ID + "change_container_view",
    )

    /** Starting a new receipt (scan IBR label). Blocked while a container is still open. */
    const val START_NEW_RECEIPT_SCREEN =
        "com.ss.android.sky.wms.inbound.entry.entryorder.ScannerEntryOrderActivity"

    /** Home screens. A warning banner is shown here while a container is still open. */
    val HOME_SCREENS = setOf(
        "com.ss.android.sky.wmshome.ui.WmsHomeActivity",
        "com.ss.android.sky.home.ui.HomeActivity",
    )

    /**
     * Button labels that close a container, in every language the WMS app ships.
     * Tapping a button with one of these exact labels clears the open-container reminder.
     */
    val CLOSE_LABELS = listOf(
        // English
        "Close Container", "Close container", "Finish container",
        // German
        "Container schließen", "Behälter schließen", "Container abschließen",
        // Chinese
        "完成容器", "关闭容器", "完结容器",
        // French
        "Fermer le conteneur", "Terminer le conteneur",
        // Spanish
        "Cerrar contenedor", "Finalizar contenedor",
        // Italian
        "Chiudi contenitore", "Chiudere il contenitore", "Contenitore di finitura",
        // Vietnamese
        "Đóng thùng chứa", "Hoàn thành thùng chứa",
        // Thai
        "ปิดคอนเทนเนอร์", "เสร็จสิ้นภาชนะ",
    )
}
