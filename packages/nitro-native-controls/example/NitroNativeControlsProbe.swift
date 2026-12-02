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

  /// Brings the app forward on the Examples tab: a tap that missed its target can leave another
  /// tab selected, and every later test would then look for controls that aren't there.
  private func openControls() {
    openControls()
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

  func testPicker() throws {
    openControls()
    let fruit = app.descendants(matching: .any)["fruit picker"]
    XCTAssertTrue(fruit.waitForExistence(timeout: 20), "the Controls screen did not show")
    reveal(fruit)
    print("PROBE start: '\(label(containing: "fruit:"))' type=\(fruit.elementType.rawValue) frame=\(fruit.frame) value=\(value(fruit))")
    fruit.tap()
    sleep(1)
    let option = app.buttons["A very long cherry name"].firstMatch
    print("PROBE menu open: option exists=\(option.exists) hittable=\(option.exists && option.isHittable) windows=\(app.windows.count)")
    if option.exists { option.tap() }
    sleep(1)
    print("PROBE after pick: '\(label(containing: "fruit:"))' frame=\(fruit.frame) value=\(value(fruit))")
    let small = app.buttons["Small"].firstMatch
    print("PROBE radio small exists=\(small.exists) selected=\(small.exists && small.isSelected)")
    if small.exists { reveal(small); small.tap() }
    sleep(1)
    print("PROBE radio after tap: small selected=\(small.exists && small.isSelected)")
    let day = app.descendants(matching: .any)["day picker"]
    print("PROBE wheel type=\(day.elementType.rawValue) frame=\(day.frame) value=\(value(day))")
  }
}
