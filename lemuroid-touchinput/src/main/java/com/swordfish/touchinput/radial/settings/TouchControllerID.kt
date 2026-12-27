package com.swordfish.touchinput.radial.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.layouts.Arcade4Left
import com.swordfish.touchinput.radial.layouts.Arcade4Right
import com.swordfish.touchinput.radial.layouts.Arcade6Left
import com.swordfish.touchinput.radial.layouts.Arcade6Right
import com.swordfish.touchinput.radial.layouts.Atari2600Left
import com.swordfish.touchinput.radial.layouts.Atari2600Right
import com.swordfish.touchinput.radial.layouts.Atari5200Center
import com.swordfish.touchinput.radial.layouts.Atari5200Left
import com.swordfish.touchinput.radial.layouts.Atari5200Right
import com.swordfish.touchinput.radial.layouts.AtariJaguarCenter
import com.swordfish.touchinput.radial.layouts.AtariJaguarLeft
import com.swordfish.touchinput.radial.layouts.AtariJaguarRight
import com.swordfish.touchinput.radial.layouts.Atari7800Center
import com.swordfish.touchinput.radial.layouts.Atari7800Left
import com.swordfish.touchinput.radial.layouts.Atari7800Right
import com.swordfish.touchinput.radial.layouts.Atari800Center
import com.swordfish.touchinput.radial.layouts.Atari800Left
import com.swordfish.touchinput.radial.layouts.Atari800Right
import com.swordfish.touchinput.radial.layouts.ColecoCenter
import com.swordfish.touchinput.radial.layouts.ColecoLeft
import com.swordfish.touchinput.radial.layouts.ColecoRight
import com.swordfish.touchinput.radial.layouts.DOSLeft
import com.swordfish.touchinput.radial.layouts.DOSRight
import com.swordfish.touchinput.radial.layouts.DesmumeCenter
import com.swordfish.touchinput.radial.layouts.DesmumeLeft
import com.swordfish.touchinput.radial.layouts.DesmumeRight
import com.swordfish.touchinput.radial.layouts.DreamcastLeft
import com.swordfish.touchinput.radial.layouts.DreamcastRight
import com.swordfish.touchinput.radial.layouts.GBACenter
import com.swordfish.touchinput.radial.layouts.GBALeft
import com.swordfish.touchinput.radial.layouts.GBARight
import com.swordfish.touchinput.radial.layouts.GBCenter
import com.swordfish.touchinput.radial.layouts.GBLeft
import com.swordfish.touchinput.radial.layouts.GBRight
import com.swordfish.touchinput.radial.layouts.GGLeft
import com.swordfish.touchinput.radial.layouts.GGRight
import com.swordfish.touchinput.radial.layouts.Genesis3Left
import com.swordfish.touchinput.radial.layouts.Genesis3Right
import com.swordfish.touchinput.radial.layouts.Genesis6Left
import com.swordfish.touchinput.radial.layouts.Genesis6Right
import com.swordfish.touchinput.radial.layouts.J2meCenter
import com.swordfish.touchinput.radial.layouts.J2meLeft
import com.swordfish.touchinput.radial.layouts.J2meRight
import com.swordfish.touchinput.radial.layouts.LynxLeft
import com.swordfish.touchinput.radial.layouts.LynxRight
import com.swordfish.touchinput.radial.layouts.MSXCenter
import com.swordfish.touchinput.radial.layouts.MSXLeft
import com.swordfish.touchinput.radial.layouts.MSXRight
import com.swordfish.touchinput.radial.layouts.MelonDSCenter
import com.swordfish.touchinput.radial.layouts.MelonDSLeft
import com.swordfish.touchinput.radial.layouts.MelonDSRight
import com.swordfish.touchinput.radial.layouts.N64Center
import com.swordfish.touchinput.radial.layouts.N64Left
import com.swordfish.touchinput.radial.layouts.N64Right
import com.swordfish.touchinput.radial.layouts.NESCenter
import com.swordfish.touchinput.radial.layouts.NESLeft
import com.swordfish.touchinput.radial.layouts.NESRight
import com.swordfish.touchinput.radial.layouts.NGPLeft
import com.swordfish.touchinput.radial.layouts.NGPRight
import com.swordfish.touchinput.radial.layouts.Nintendo3DSCenter
import com.swordfish.touchinput.radial.layouts.Nintendo3DSLeft
import com.swordfish.touchinput.radial.layouts.Nintendo3DSRight
import com.swordfish.touchinput.radial.layouts.PCECenter
import com.swordfish.touchinput.radial.layouts.PCELeft
import com.swordfish.touchinput.radial.layouts.PCERight
import com.swordfish.touchinput.radial.layouts.PSPCenter
import com.swordfish.touchinput.radial.layouts.PSPLeft
import com.swordfish.touchinput.radial.layouts.PSPRight
import com.swordfish.touchinput.radial.layouts.PSVitaLeft
import com.swordfish.touchinput.radial.layouts.PSVitaRight
import com.swordfish.touchinput.radial.layouts.PSXDualShockCenter
import com.swordfish.touchinput.radial.layouts.PSXDualShockLeft
import com.swordfish.touchinput.radial.layouts.PSXDualShockRight
import com.swordfish.touchinput.radial.layouts.PSXLeft
import com.swordfish.touchinput.radial.layouts.PSXRight
import com.swordfish.touchinput.radial.layouts.PokeminiCenter
import com.swordfish.touchinput.radial.layouts.PokeminiLeft
import com.swordfish.touchinput.radial.layouts.ThreeDOCenter
import com.swordfish.touchinput.radial.layouts.ThreeDOLeft
import com.swordfish.touchinput.radial.layouts.ThreeDORight
import com.swordfish.touchinput.radial.layouts.PokeminiRight
import com.swordfish.touchinput.radial.layouts.SMSLeft
import com.swordfish.touchinput.radial.layouts.SMSRight
import com.swordfish.touchinput.radial.layouts.SNESCenter
import com.swordfish.touchinput.radial.layouts.SNESLeft
import com.swordfish.touchinput.radial.layouts.SNESRight
import com.swordfish.touchinput.radial.layouts.Saturn3DLeft
import com.swordfish.touchinput.radial.layouts.SaturnLeft
import com.swordfish.touchinput.radial.layouts.SaturnRight
import com.swordfish.touchinput.radial.layouts.VBCenter
import com.swordfish.touchinput.radial.layouts.VBLeft
import com.swordfish.touchinput.radial.layouts.VBRight
import com.swordfish.touchinput.radial.layouts.VectrexLeft
import com.swordfish.touchinput.radial.layouts.VectrexRight
import com.swordfish.touchinput.radial.layouts.WSLandscapeLeft
import com.swordfish.touchinput.radial.layouts.WSLandscapeRight
import com.swordfish.touchinput.radial.layouts.WSPortraitLeft
import com.swordfish.touchinput.radial.layouts.WSPortraitRight
import com.swordfish.touchinput.radial.layouts.GameCubeCenter
import com.swordfish.touchinput.radial.layouts.GameCubeLeft
import com.swordfish.touchinput.radial.layouts.GameCubeRight
import com.swordfish.touchinput.radial.layouts.WiiClassicCenter
import com.swordfish.touchinput.radial.layouts.WiiClassicLeft
import com.swordfish.touchinput.radial.layouts.WiiClassicRight
import com.swordfish.touchinput.radial.layouts.WiiNunchukCenter
import com.swordfish.touchinput.radial.layouts.WiiNunchukLeft
import com.swordfish.touchinput.radial.layouts.WiiNunchukRight
import com.swordfish.touchinput.radial.layouts.WiiRemoteCenter
import com.swordfish.touchinput.radial.layouts.WiiRemoteLeft
import com.swordfish.touchinput.radial.layouts.WiiRemoteRight
import gg.padkit.PadKitScope

enum class TouchControllerID {
    GB,
    NES,
    DESMUME,
    MELONDS,
    PSX,
    PSX_DUALSHOCK,
    N64,
    PSP,
    SNES,
    GBA,
    GENESIS_3,
    GENESIS_6,
    ATARI2600,
    SMS,
    GG,
    ARCADE_4,
    ARCADE_6,
    LYNX,
    ATARI7800,
    PCE,
    NGP,
    DOS,
    WS_LANDSCAPE,
    WS_PORTRAIT,
    NINTENDO_3DS,
    VB,
    POKEMINI,
    VECTREX,
    DREAMCAST,
    SATURN,
    SATURN_3D,
    COLECOVISION,
    ATARI5200,
    ATARI5200_ANALOG,
    THREE_DO,
    ATARI_JAGUAR,
    ATARI800,
    MSX,
    MSX_KEYBOARD,
    GAMECUBE,
    WII_NUNCHUK,
    WII_SIDEWAYS,
    WII_UPRIGHT,
    WII_CLASSIC,
    WII_CLASSIC_PRO,
    PSVITA,
    PS2,
    J2ME_PHONE,
    J2ME_KEYPAD,
    ;

    class Config(
        val leftComposable: @Composable PadKitScope.(
            modifier: Modifier,
            settings: TouchControllerSettingsManager.Settings,
        ) -> Unit,
        val rightComposable: @Composable PadKitScope.(
            modifier: Modifier,
            settings: TouchControllerSettingsManager.Settings,
        ) -> Unit,
        val centerComposable: (@Composable PadKitScope.(
            modifier: Modifier,
            settings: TouchControllerSettingsManager.Settings,
        ) -> Unit)? = null,
    )

    companion object {
        fun getConfig(id: TouchControllerID): Config {
            return when (id) {
                GB ->
                    Config(
                        { modifier, settings -> GBLeft(modifier, settings) },
                        { modifier, settings -> GBRight(modifier, settings) },
                        { modifier, settings -> GBCenter(modifier, settings) },
                    )

                NES ->
                    Config(
                        { modifier, settings -> NESLeft(modifier, settings) },
                        { modifier, settings -> NESRight(modifier, settings) },
                        { modifier, settings -> NESCenter(modifier, settings) },
                    )

                DESMUME ->
                    Config(
                        { modifier, settings -> DesmumeLeft(modifier, settings) },
                        { modifier, settings -> DesmumeRight(modifier, settings) },
                        { modifier, settings -> DesmumeCenter(modifier, settings) },
                    )

                MELONDS ->
                    Config(
                        { modifier, settings -> MelonDSLeft(modifier, settings) },
                        { modifier, settings -> MelonDSRight(modifier, settings) },
                        { modifier, settings -> MelonDSCenter(modifier, settings) },
                    )

                PSX ->
                    Config(
                        { modifier, settings -> PSXLeft(modifier, settings) },
                        { modifier, settings -> PSXRight(modifier, settings) },
                    )

                PSX_DUALSHOCK,
                PS2,
                ->
                    Config(
                        { modifier, settings -> PSXDualShockLeft(modifier, settings) },
                        { modifier, settings -> PSXDualShockRight(modifier, settings) },
                        { modifier, settings -> PSXDualShockCenter(modifier, settings) },
                    )

                N64 ->
                    Config(
                        { modifier, settings -> N64Left(modifier, settings) },
                        { modifier, settings -> N64Right(modifier, settings) },
                        { modifier, settings -> N64Center(modifier, settings) },
                    )

                PSP ->
                    Config(
                        { modifier, settings -> PSPLeft(modifier, settings) },
                        { modifier, settings -> PSPRight(modifier, settings) },
                        { modifier, settings -> PSPCenter(modifier, settings) },
                    )

                SNES ->
                    Config(
                        { modifier, settings -> SNESLeft(modifier, settings) },
                        { modifier, settings -> SNESRight(modifier, settings) },
                        { modifier, settings -> SNESCenter(modifier, settings) },
                    )

                GBA ->
                    Config(
                        { modifier, settings -> GBALeft(modifier, settings) },
                        { modifier, settings -> GBARight(modifier, settings) },
                        { modifier, settings -> GBACenter(modifier, settings) },
                    )

                GENESIS_3 ->
                    Config(
                        { modifier, settings -> Genesis3Left(modifier, settings) },
                        { modifier, settings -> Genesis3Right(modifier, settings) },
                    )

                GENESIS_6 ->
                    Config(
                        { modifier, settings -> Genesis6Left(modifier, settings) },
                        { modifier, settings -> Genesis6Right(modifier, settings) },
                    )

                ATARI2600 ->
                    Config(
                        { modifier, settings -> Atari2600Left(modifier, settings) },
                        { modifier, settings -> Atari2600Right(modifier, settings) },
                    )

                SMS ->
                    Config(
                        { modifier, settings -> SMSLeft(modifier, settings) },
                        { modifier, settings -> SMSRight(modifier, settings) },
                    )

                GG ->
                    Config(
                        { modifier, settings -> GGLeft(modifier, settings) },
                        { modifier, settings -> GGRight(modifier, settings) },
                    )

                ARCADE_4 ->
                    Config(
                        { modifier, settings -> Arcade4Left(modifier, settings) },
                        { modifier, settings -> Arcade4Right(modifier, settings) },
                    )

                ARCADE_6 ->
                    Config(
                        { modifier, settings -> Arcade6Left(modifier, settings) },
                        { modifier, settings -> Arcade6Right(modifier, settings) },
                    )

                LYNX ->
                    Config(
                        { modifier, settings -> LynxLeft(modifier, settings) },
                        { modifier, settings -> LynxRight(modifier, settings) },
                    )

                ATARI7800 ->
                    Config(
                        { modifier, settings -> Atari7800Left(modifier, settings) },
                        { modifier, settings -> Atari7800Right(modifier, settings) },
                        { modifier, settings -> Atari7800Center(modifier, settings) },
                    )

                PCE ->
                    Config(
                        { modifier, settings -> PCELeft(modifier, settings) },
                        { modifier, settings -> PCERight(modifier, settings) },
                        { modifier, settings -> PCECenter(modifier, settings) },
                    )

                NGP ->
                    Config(
                        { modifier, settings -> NGPLeft(modifier, settings) },
                        { modifier, settings -> NGPRight(modifier, settings) },
                    )

                DOS ->
                    Config(
                        { modifier, settings -> DOSLeft(modifier, settings) },
                        { modifier, settings -> DOSRight(modifier, settings) },
                    )

                WS_LANDSCAPE ->
                    Config(
                        { modifier, settings -> WSLandscapeLeft(modifier, settings) },
                        { modifier, settings -> WSLandscapeRight(modifier, settings) },
                    )

                WS_PORTRAIT ->
                    Config(
                        { modifier, settings -> WSPortraitLeft(modifier, settings) },
                        { modifier, settings -> WSPortraitRight(modifier, settings) },
                    )

                NINTENDO_3DS ->
                    Config(
                        { modifier, settings -> Nintendo3DSLeft(modifier, settings) },
                        { modifier, settings -> Nintendo3DSRight(modifier, settings) },
                        { modifier, settings -> Nintendo3DSCenter(modifier, settings) },
                    )

                VB ->
                    Config(
                        { modifier, settings -> VBLeft(modifier, settings) },
                        { modifier, settings -> VBRight(modifier, settings) },
                        { modifier, settings -> VBCenter(modifier, settings) },
                    )

                POKEMINI ->
                    Config(
                        { modifier, settings -> PokeminiLeft(modifier, settings) },
                        { modifier, settings -> PokeminiRight(modifier, settings) },
                        { modifier, settings -> PokeminiCenter(modifier, settings) },
                    )

                VECTREX ->
                    Config(
                        { modifier, settings -> VectrexLeft(modifier, settings) },
                        { modifier, settings -> VectrexRight(modifier, settings) },
                    )

                DREAMCAST ->
                    Config(
                        { modifier, settings -> DreamcastLeft(modifier, settings) },
                        { modifier, settings -> DreamcastRight(modifier, settings) },
                    )

                SATURN ->
                    Config(
                        { modifier, settings -> SaturnLeft(modifier, settings) },
                        { modifier, settings -> SaturnRight(modifier, settings, is3D = false) },
                    )

                SATURN_3D ->
                    Config(
                        { modifier, settings -> Saturn3DLeft(modifier, settings) },
                        { modifier, settings -> SaturnRight(modifier, settings, is3D = true) },
                    )

                COLECOVISION ->
                    Config(
                        { modifier, settings -> ColecoLeft(modifier, settings) },
                        { modifier, settings -> ColecoRight(modifier, settings) },
                        { modifier, settings -> ColecoCenter(modifier, settings) },
                    )

                ATARI5200 ->
                    Config(
                        { modifier, settings -> Atari5200Left(modifier, settings, useAnalogStick = false) },
                        { modifier, settings -> Atari5200Right(modifier, settings) },
                        { modifier, settings -> Atari5200Center(modifier, settings) },
                    )

                ATARI5200_ANALOG ->
                    Config(
                        { modifier, settings -> Atari5200Left(modifier, settings, useAnalogStick = true) },
                        { modifier, settings -> Atari5200Right(modifier, settings) },
                        { modifier, settings -> Atari5200Center(modifier, settings) },
                    )

                THREE_DO ->
                    Config(
                        { modifier, settings -> ThreeDOLeft(modifier, settings) },
                        { modifier, settings -> ThreeDORight(modifier, settings) },
                        { modifier, settings -> ThreeDOCenter(modifier, settings) },
                    )

                ATARI_JAGUAR ->
                    Config(
                        { modifier, settings -> AtariJaguarLeft(modifier, settings) },
                        { modifier, settings -> AtariJaguarRight(modifier, settings) },
                        { modifier, settings -> AtariJaguarCenter(modifier, settings) },
                    )

                ATARI800 ->
                    Config(
                        { modifier, settings -> Atari800Left(modifier, settings) },
                        { modifier, settings -> Atari800Right(modifier, settings) },
                        { modifier, settings -> Atari800Center(modifier, settings) },
                    )

                MSX ->
                    Config(
                        { modifier, settings -> MSXLeft(modifier, settings, isKeyboardMap = false) },
                        { modifier, settings -> MSXRight(modifier, settings, isKeyboardMap = false) },
                        { modifier, settings -> MSXCenter(modifier, settings) },
                    )

                MSX_KEYBOARD ->
                    Config(
                        { modifier, settings -> MSXLeft(modifier, settings, isKeyboardMap = true) },
                        { modifier, settings -> MSXRight(modifier, settings, isKeyboardMap = true) },
                    )

                GAMECUBE ->
                    Config(
                        { modifier, settings -> GameCubeLeft(modifier, settings) },
                        { modifier, settings -> GameCubeRight(modifier, settings) },
                        { modifier, settings -> GameCubeCenter(modifier, settings) },
                    )

                WII_NUNCHUK ->
                    Config(
                        { modifier, settings -> WiiNunchukLeft(modifier, settings) },
                        { modifier, settings -> WiiNunchukRight(modifier, settings) },
                        { modifier, settings -> WiiNunchukCenter(modifier, settings) },
                    )

                WII_SIDEWAYS ->
                    Config(
                        { modifier, settings -> WiiRemoteLeft(modifier, settings) },
                        { modifier, settings -> WiiRemoteRight(modifier, settings, isSideways = true) },
                        { modifier, settings -> WiiRemoteCenter(modifier, settings) },
                    )

                WII_UPRIGHT ->
                    Config(
                        { modifier, settings -> WiiRemoteLeft(modifier, settings) },
                        { modifier, settings -> WiiRemoteRight(modifier, settings, isSideways = false) },
                        { modifier, settings -> WiiRemoteCenter(modifier, settings) },
                    )

                WII_CLASSIC ->
                    Config(
                        { modifier, settings -> WiiClassicLeft(modifier, settings, isPro = false) },
                        { modifier, settings -> WiiClassicRight(modifier, settings, isPro = false) },
                        { modifier, settings -> WiiClassicCenter(modifier, settings) },
                    )

                WII_CLASSIC_PRO ->
                    Config(
                        { modifier, settings -> WiiClassicLeft(modifier, settings, isPro = true) },
                        { modifier, settings -> WiiClassicRight(modifier, settings, isPro = true) },
                        { modifier, settings -> WiiClassicCenter(modifier, settings) },
                    )

                PSVITA ->
                    Config(
                        { modifier, settings -> PSVitaLeft(modifier, settings) },
                        { modifier, settings -> PSVitaRight(modifier, settings) },
                    )

                J2ME_PHONE,
                J2ME_KEYPAD,
                ->
                    Config(
                        { modifier, settings -> J2meLeft(modifier, settings) },
                        { modifier, settings -> J2meRight(modifier, settings) },
                        { modifier, settings -> J2meCenter(modifier, settings) },
                    )
            }
        }
    }
}
