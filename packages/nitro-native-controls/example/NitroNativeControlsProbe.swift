// Real-input probe for nitro-native-controls in NitroUI's example app. scripts/run-ui-probe.sh
// runs it from react-native-nitro-ui's UI-test target, against the NitroUI app by bundle id.
import XCTest

final class NitroNativeControlsProbe: XCTestCase {
  private let app = XCUIApplication(bundleIdentifier: "com.margelo.NitroUI-Example")

  private func value(_ element: XCUIElement) -> String {
    String(describing: element.value ?? "nil")
  }

  private func label(containing text: String) -> String {
    let match = app.staticTexts.containing(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
    return match.exists ? match.label : "(no label containing \(text))"
  }

  /// Launches the app afresh on the Examples tab.
  private func openControls() {
    // A fresh launch per test: a field left focused keeps the keyboard up over the controls, and
    // state from one test (a pick, a toggle) would change what the next one starts from.
    app.terminate()
    app.activate()
    let examples = app.buttons["Examples"].firstMatch
    if examples.waitForExistence(timeout: 10) { examples.tap() }
  }

  /// Scrolls until `element` is on screen and clear of the floating tab bar, which sits over the
  /// bottom of the screen and would take a tap meant for something under it.
  private func reveal(_ element: XCUIElement) {
    let screen = app.windows.firstMatch.frame
    for _ in 0..<16 {
      guard element.exists else { app.swipeUp(); continue }
      let frame = element.frame
      if frame.maxY > screen.maxY - 140 {
        app.swipeUp(velocity: .slow)
      } else if frame.minY < screen.minY + 120 {
        app.swipeDown(velocity: .slow)
      } else {
        return
      }
    }
  }

  func testSwitch() throws {
    openControls()
    let controlled = app.switches["controlled switch"]
    XCTAssertTrue(controlled.waitForExistence(timeout: 20), "the Controls screen did not show")

    let report = { (step: String) in
      print("PROBE \(step): controlled=\(self.value(controlled)) text='\(self.label(containing: "controlled:"))'")
    }
    report("start")
    controlled.tap()
    sleep(1)
    report("after tap 1")
    controlled.tap()
    sleep(1)
    report("after tap 2")

    let rejecting = app.switches["rejecting switch"]
    print("PROBE rejecting before=\(value(rejecting))")
    rejecting.tap()
    sleep(1)
    print("PROBE rejecting after tap=\(value(rejecting))")

    let uncontrolled = app.switches["uncontrolled off"]
    print("PROBE uncontrolled before=\(value(uncontrolled))")
    uncontrolled.tap()
    sleep(1)
    print("PROBE uncontrolled after tap=\(value(uncontrolled))")

    let disabled = app.switches["disabled switch"]
    print("PROBE disabled enabled=\(disabled.isEnabled) value=\(value(disabled))")
    disabled.tap()
    sleep(1)
    print("PROBE disabled after tap=\(value(disabled))")

    for name in ["controlled switch", "uncontrolled off", "sized switch"] {
      print("PROBE frame \(name)=\(app.switches[name].frame)")
    }
    let shot = XCTAttachment(screenshot: app.screenshot())
    shot.lifetime = .keepAlways
    add(shot)
  }

  func testProgressSliderSegments() throws {
    openControls()
    // The slider is an adjustable accessibility element, which XCUITest reports as `Other`.
    let slider = app.descendants(matching: .any)["level slider"]
    guard slider.waitForExistence(timeout: 20) else {
      for line in app.debugDescription.split(separator: "\n") where line.contains("lider") || line.contains("segment") || line.contains("progress") || line.contains("Long") {
        print("PROBE tree: \(line)")
      }
      XCTFail("no 'level slider' slider")
      return
    }
    reveal(slider)
    let resizing = app.descendants(matching: .any)["resizing segments"]
    let progress = app.descendants(matching: .any)["linear progress"]
    print("PROBE start: level='\(label(containing: "level:"))' slider=\(value(slider)) progress=\(value(progress)) progressFrame=\(progress.frame)")
    // SwiftUI's slider doesn't jump to a tap on its track: drag the thumb, at 0.25, to 0.8.
    let thumb = slider.coordinate(withNormalizedOffset: CGVector(dx: 0.27, dy: 0.5))
    thumb.press(forDuration: 0.1, thenDragTo: slider.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)))
    sleep(1)
    print("PROBE after adjust: level='\(label(containing: "level:"))' slider=\(value(slider)) progress=\(value(progress))")
    let disabledSlider = app.descendants(matching: .any)["disabled slider"]
    print("PROBE disabled slider enabled=\(disabledSlider.isEnabled) value=\(value(disabledSlider))")

    print("PROBE segments before: '\(label(containing: "segment:"))' resizingFrame=\(resizing.frame)")
    reveal(resizing)
    app.buttons["Long labels"].firstMatch.tap()
    sleep(1)
    print("PROBE segments after: '\(label(containing: "segment:"))' resizingFrame=\(resizing.frame)")
    let segmentsTree = app.descendants(matching: .any).matching(NSPredicate(format: "label == 'segments' OR label == 'resizing segments'"))
    for index in 0..<segmentsTree.count {
      let element = segmentsTree.element(boundBy: index)
      print("PROBE tree \(index): type=\(element.elementType.rawValue) frame=\(element.frame)")
    }
  }

  func testCheckbox() throws {
    openControls()
    let controlled = app.descendants(matching: .any)["accept checkbox"]
    XCTAssertTrue(controlled.waitForExistence(timeout: 20), "the Controls screen did not show")
    let growing = app.descendants(matching: .any)["growing checkbox"]
    reveal(growing)
    let report = { (step: String) in
      print("PROBE \(step): accept=\(self.value(controlled)) text='\(self.label(containing: "accepted:"))' growing=\(self.value(growing)) growingFrame=\(growing.frame)")
    }
    report("start")
    reveal(controlled)
    controlled.tap()
    sleep(1)
    report("after accept tap")
    reveal(growing)
    growing.tap()
    sleep(1)
    report("after growing tap")
    let disabled = app.descendants(matching: .any)["disabled checkbox"]
    reveal(disabled)
    print("PROBE disabled before=\(value(disabled)) enabled=\(disabled.isEnabled)")
    disabled.tap()
    sleep(1)
    print("PROBE disabled after=\(value(disabled))")
    let square = app.descendants(matching: .any)["square checkbox"]
    reveal(square)
    print("PROBE square before=\(value(square)) frame=\(square.frame)")
    square.tap()
    sleep(1)
    print("PROBE square after=\(value(square))")
  }

  func testTextField() throws {
    openControls()
    let name = app.textFields["name field"]
    XCTAssertTrue(name.waitForExistence(timeout: 20), "the Controls screen did not show")
    reveal(name)
    let notes = app.textViews["notes field"]
    let short = app.textFields["short field"]
    print("PROBE start: '\(label(containing: "name:"))' notesFrame=\(notes.frame) keyboard=\(app.keyboards.count)")

    reveal(app.staticTexts["Focus the name field"])
    app.staticTexts["Focus the name field"].tap()
    sleep(1)
    print("PROBE after focus button: '\(label(containing: "name:"))' keyboard=\(app.keyboards.count)")
    name.typeText("hello\n")
    sleep(1)
    print("PROBE after typing: '\(label(containing: "name:"))' field=\(value(name)) keyboard=\(app.keyboards.count)")

    reveal(short)
    short.tap()
    short.typeText("abcdefgh")
    sleep(1)
    print("PROBE short field=\(value(short))")

    reveal(notes)
    notes.tap()
    notes.typeText("one\ntwo\nthree\nfour")
    sleep(1)
    print("PROBE notes after typing: frame=\(notes.frame) value=\(value(notes).replacingOccurrences(of: "\n", with: "|"))")
    let readonly = app.descendants(matching: .any)["readonly field"]
    print("PROBE readonly frame=\(readonly.frame) value=\(value(readonly))")
  }

  /// The styled single-line field (`submitBehavior="submit"`: keeps focus) and the multiline field
  /// that submits on return (`blurAndSubmit`). Also screenshots the look.
  func testStyledTextField() throws {
    openControls()
    let styled = app.textFields["styled field"]
    XCTAssertTrue(styled.waitForExistence(timeout: 20), "the Controls screen did not show")
    reveal(styled)
    let shot = XCTAttachment(screenshot: app.screenshot())
    shot.lifetime = .keepAlways
    add(shot)
    try app.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "/tmp/probe-styled-before.png"))
    print("PROBE styled placeholder=\(styled.placeholderValue ?? "nil") frame=\(styled.frame)")
    styled.tap()
    styled.typeText("abc")
    try app.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "/tmp/probe-styled-typed.png"))
    styled.typeText("\n")
    sleep(1)
    print("PROBE styled after return: '\(label(containing: "styled submitted:"))' keyboard=\(app.keyboards.count) value=\(value(styled))")

    let multi = app.textViews["multiline submit field"]
    reveal(multi)
    multi.tap()
    multi.typeText("line")
    multi.typeText("\n")
    sleep(1)
    print("PROBE multiline after return: '\(label(containing: "styled submitted:"))' keyboard=\(app.keyboards.count) value=\(value(multi).replacingOccurrences(of: "\n", with: "|"))")
  }

  func testPicker() throws {
    openControls()
    let fruit = app.descendants(matching: .any)["fruit picker"]
    XCTAssertTrue(fruit.waitForExistence(timeout: 20), "the Controls screen did not show")
    reveal(fruit)
    print("PROBE start: '\(label(containing: "fruit:"))' type=\(fruit.elementType.rawValue) frame=\(fruit.frame) value=\(value(fruit))")
    fruit.tap()
    sleep(1)
    let option = app.buttons["A very long cherry name"].firstMatch
    _ = option.waitForExistence(timeout: 5)
    print("PROBE menu open: option exists=\(option.exists) hittable=\(option.exists && option.isHittable) windows=\(app.windows.count)")
    if option.exists { option.tap() }
    sleep(1)
    print("PROBE after pick: '\(label(containing: "fruit:"))' frame=\(fruit.frame) value=\(value(fruit))")
    let small = app.buttons["Small"].firstMatch
    reveal(app.descendants(matching: .any)["size picker"])
    print("PROBE radio small exists=\(small.exists) selected=\(small.exists && small.isSelected)")
    if small.exists { reveal(small); small.tap() }
    sleep(1)
    print("PROBE radio after tap: small selected=\(small.exists && small.isSelected)")
    let day = app.descendants(matching: .any)["day picker"]
    print("PROBE wheel type=\(day.elementType.rawValue) frame=\(day.frame) value=\(value(day))")
  }

  func testPresentations() throws {
    openControls()
    XCTAssertTrue(app.descendants(matching: .any)["level slider"].waitForExistence(timeout: 20), "the Controls screen did not show")

    // Menu: SwiftUI's, presented by UIKit from this view's window.
    let actions = app.buttons["actions menu"].firstMatch
    reveal(actions)
    print("PROBE menu before: '\(label(containing: "picked:"))' exists=\(actions.exists)")
    actions.tap()
    sleep(1)
    let copy = app.buttons["Copy"].firstMatch
    _ = copy.waitForExistence(timeout: 5)
    print("PROBE menu open: copy=\(copy.exists) '\(label(containing: "picked:"))'")
    if copy.exists { copy.tap() }
    sleep(1)
    print("PROBE menu after: '\(label(containing: "picked:"))'")

    // ContextMenu: a long press on the card.
    let card = app.staticTexts["Long-press this card"]
    reveal(card)
    card.press(forDuration: 1.2)
    sleep(1)
    let duplicate = app.buttons["Duplicate"].firstMatch
    _ = duplicate.waitForExistence(timeout: 5)
    print("PROBE context open: duplicate=\(duplicate.exists) '\(label(containing: "taps:"))'")
    if duplicate.exists { duplicate.tap() }
    sleep(1)
    print("PROBE context after: '\(label(containing: "taps:"))'")

    // Alert: in a window of its own.
    let showAlert = app.staticTexts["Show alert"]
    reveal(showAlert)
    showAlert.tap()
    sleep(1)
    let alert = app.alerts.firstMatch
    _ = alert.waitForExistence(timeout: 5)
    print("PROBE alert: exists=\(alert.exists) title=\(alert.exists ? alert.label : "-") '\(label(containing: "alert:"))'")
    let discard = alert.buttons["Discard"]
    if discard.exists { discard.tap() }
    sleep(1)
    print("PROBE alert after: '\(label(containing: "alert:"))' alerts=\(app.alerts.count)")

    // Confirmation: an action sheet.
    let showSheet = app.staticTexts["Show sheet"]
    reveal(showSheet)
    showSheet.tap()
    sleep(1)
    let mail = app.sheets.firstMatch.buttons["Mail"]
    _ = mail.waitForExistence(timeout: 5)
    print("PROBE sheet: mail=\(mail.exists) sheets=\(app.sheets.count)")
    if mail.exists { mail.tap() }
    sleep(1)
    print("PROBE sheet after: '\(label(containing: "alert:"))'")

    // DatePicker: the compact field opens a popover from the containing view controller.
    let date = app.descendants(matching: .any)["compact date"]
    reveal(date)
    print("PROBE date before: '\(label(containing: "when:"))' type=\(date.elementType.rawValue) frame=\(date.frame)")
    date.tap()
    sleep(2)
    print("PROBE date popover: datePickers=\(app.datePickers.count) popovers=\(app.popovers.count)")
    let day = app.buttons.matching(NSPredicate(format: "label CONTAINS[c] %@", "December 24")).firstMatch
    print("PROBE date day24 exists=\(day.exists)")
    if day.exists { day.tap() }
    sleep(1)
    print("PROBE date after: '\(label(containing: "when:"))'")

  }

  /// Prints what is on screen after a tap that should present something.
  private func dump(_ step: String) {
    let interesting = ["Apple", "Banana", "cherry", "Copy", "Share", "Duplicate", "Discard", "Mail", "Small", "Large", "Window", "Alert", "Sheet", "Menu", "Popover", "ContextMenu", "CollectionView", "Cell"]
    for line in app.debugDescription.split(separator: "\n") where interesting.contains(where: { line.contains($0) }) {
      print("PROBE \(step): \(line.trimmingCharacters(in: .whitespaces))")
    }
  }

  func testDiagnosePresentations() throws {
    openControls()
    XCTAssertTrue(app.descendants(matching: .any)["level slider"].waitForExistence(timeout: 20))
    let fruit = app.descendants(matching: .any)["fruit picker"]
    reveal(fruit)
    print("PROBE fruit frame=\(fruit.frame) hittable=\(fruit.isHittable)")
    fruit.tap()
    sleep(2)
    dump("after fruit tap")
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.1)).tap()
    sleep(1)
    let actions = app.buttons["actions menu"].firstMatch
    reveal(actions)
    print("PROBE actions frame=\(actions.frame) hittable=\(actions.isHittable)")
    actions.tap()
    sleep(2)
    dump("after actions tap")
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.1)).tap()
    sleep(1)
    let showAlert = app.staticTexts["Show alert"]
    reveal(showAlert)
    print("PROBE show alert frame=\(showAlert.frame) hittable=\(showAlert.isHittable) '\(label(containing: "alert:"))'")
    showAlert.tap()
    sleep(2)
    print("PROBE after show alert: '\(label(containing: "alert:"))' alerts=\(app.alerts.count)")
    dump("after show alert")
  }

  /// The inline calendar must end above the heading under it: it drew over it once, measured short.
  func testInlineDatePickerHeight() throws {
    openControls()
    let menuHeading = app.staticTexts["Menu"]
    XCTAssertTrue(app.descendants(matching: .any)["level slider"].waitForExistence(timeout: 20))
    reveal(menuHeading)
    sleep(1)
    for index in 0..<app.datePickers.count {
      print("PROBE datePicker \(index) frame=\(app.datePickers.element(boundBy: index).frame)")
    }
    print("PROBE menu heading frame=\(menuHeading.frame)")
  }
}
