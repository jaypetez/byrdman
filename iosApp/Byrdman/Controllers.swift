import Foundation
import GameController
import ByrdmanEngine

/// Game controllers and hardware keyboards (#37), through Apple's GameController framework, fed into the
/// same shared key routing as Android (`GameKeys` and `KeyRouter` in :engine, through `GameHost`'s `KeyInput`).
///
/// - Controllers (Xbox, PlayStation, MFi: any with the extended gamepad profile): A, B, X, Menu, the D-pad and
///   the left stick. Each connected pad gets a slot; its buttons and D-pad are one source and its stick another,
///   so the D-pad's up and the stick's up never let go of each other's jump.
/// - Keyboards: `GCKeyboard.coalesced`, by HID usage (the game's map of usages is shared: `HidKeys`). UIKit's
///   presses report the same keys (`GameViewController.pressesBegan`); they are used only while no GCKeyboard
///   is connected (`IosGame.gcKeyboard`).
/// - Connect and disconnect: a pad or keyboard disconnecting mid-run pauses the run.
///
/// The handlers run on the main queue (GameController's default), where the game is called. A pad and the keyboard
/// outlive the scene and keep their handlers, so those hold this object weakly: they must not keep a closed
/// scene's game alive, nor play it (#92).
final class Controllers {
    private let game: IosGame
    private var slots: [ObjectIdentifier: Int32] = [:]
    private var observers: [NSObjectProtocol] = []

    init(game: IosGame) {
        self.game = game
        let center = NotificationCenter.default
        observers.append(center.addObserver(forName: .GCControllerDidConnect, object: nil, queue: .main) { [weak self] n in
            if let c = n.object as? GCController { self?.connect(c) }
        })
        observers.append(center.addObserver(forName: .GCControllerDidDisconnect, object: nil, queue: .main) { [weak self] n in
            if let c = n.object as? GCController { self?.disconnect(c) }
        })
        observers.append(center.addObserver(forName: .GCKeyboardDidConnect, object: nil, queue: .main) { [weak self] n in
            if let k = n.object as? GCKeyboard { self?.connectKeyboard(k) }
        })
        observers.append(center.addObserver(forName: .GCKeyboardDidDisconnect, object: nil, queue: .main) { [weak self] _ in
            guard let self else { return }
            self.game.gcKeyboard = GCKeyboard.coalesced != nil
            self.game.keyboardLost()
        })
        // Already connected before the app started.
        for c in GCController.controllers() { connect(c) }
        if let k = GCKeyboard.coalesced { connectKeyboard(k) }
    }

    deinit {
        for o in observers { NotificationCenter.default.removeObserver(o) }
    }

    /// The number of pads connected now (tests and the readout).
    var count: Int { slots.count }

    private func freeSlot() -> Int32? {
        let used = Set(slots.values)
        return (0..<game.controllerSlots).first { !used.contains($0) }
    }

    func connect(_ c: GCController) {
        let key = ObjectIdentifier(c)
        guard slots[key] == nil, let pad = c.extendedGamepad, let slot = freeSlot() else { return }
        slots[key] = slot
        c.handlerQueue = .main
        func button(_ input: GCControllerButtonInput, _ k: GameKey) {
            input.pressedChangedHandler = { [weak self] _, _, pressed in _ = self?.game.controllerKey(slot: slot, key: k, down: pressed) }
        }
        button(pad.buttonA, .padA)
        button(pad.buttonB, .padB)
        button(pad.buttonX, .padX)
        button(pad.buttonMenu, .padMenu)
        button(pad.dpad.up, .up)
        button(pad.dpad.down, .down)
        button(pad.dpad.right, .right)
        pad.leftThumbstick.valueChangedHandler = { [weak self] _, x, y in self?.game.controllerStick(slot: slot, x: x, y: y) }
        // The rest do nothing in the game, but somebody is there: the screen stays on (#98), as on Android.
        let unused: [GCControllerButtonInput?] = [pad.buttonY, pad.dpad.left, pad.leftShoulder, pad.rightShoulder, pad.leftTrigger,
                                                  pad.rightTrigger, pad.buttonOptions, pad.leftThumbstickButton, pad.rightThumbstickButton]
        for b in unused { b?.pressedChangedHandler = { [weak self] _, _, _ in self?.game.noteInput() } }
        pad.rightThumbstick.valueChangedHandler = { [weak self] _, x, y in self?.game.noteStick(x: x, y: y) }
    }

    func disconnect(_ c: GCController) {
        let key = ObjectIdentifier(c)
        guard let slot = slots.removeValue(forKey: key) else { return }
        game.controllerLost(slot: slot)
    }

    private func connectKeyboard(_ k: GCKeyboard) {
        k.handlerQueue = .main
        guard let input = k.keyboardInput else { return }
        input.keyChangedHandler = { [weak self] _, _, code, pressed in
            _ = self?.game.keyboardKey(usage: Int32(truncatingIfNeeded: code.rawValue), down: pressed, fromUIKit: false)
        }
        // From now on GCKeyboard is the keyboard's one path (UIKit reports the same keys, out of step).
        game.gcKeyboard = true
    }
}
