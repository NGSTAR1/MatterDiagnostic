package com.nick.matterdiag

import com.thingclips.smart.commonbiz.bizbundle.family.api.AbsBizBundleFamilyService

class BizBundleFamilyServiceImpl :
    AbsBizBundleFamilyService() {

    private var currentHomeId: Long =
        0L

    private var currentHomeName: String =
        ""

    override fun getCurrentHomeId(): Long {

        return currentHomeId
    }

    override fun shiftCurrentFamily(
        familyId: Long,
        curName: String
    ) {

        /*
         * Important:
         * The superclass updates Tuya's internal
         * current-relation context.
         */
        super.shiftCurrentFamily(
            familyId,
            curName
        )

        currentHomeId =
            familyId

        currentHomeName =
            curName
    }

    fun getDiagnosticHomeName(): String {

        return currentHomeName
    }
}