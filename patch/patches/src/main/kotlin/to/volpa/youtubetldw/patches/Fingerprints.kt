package to.volpa.youtubetldw.patches

import app.revanced.patcher.definingClass
import app.revanced.patcher.gettingFirstMethodDeclaratively
import app.revanced.patcher.name
import app.revanced.patcher.parameterTypes
import app.revanced.patcher.patch.BytecodePatchContext
import app.revanced.patcher.returnType

internal val BytecodePatchContext.showAlertDialogMethod by gettingFirstMethodDeclaratively {
    name("showAlertDialog")
    definingClass("Ldev/cobalt/coat/BaseStarboardBridge;")
    returnType("V")
    parameterTypes("Ljava/lang/String;", "Ljava/lang/String;")
}
