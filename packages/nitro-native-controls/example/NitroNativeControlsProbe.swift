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

  func testSwitch() throws {
    app.activate()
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
    app.activate()
    // The slider is an adjustable accessibility element, which XCUITest reports as `Other`.
    let slider = app.descendants(matching: .any)["level slider"]
    guard slider.waitForExistence(timeout: 20) else {
      for line in app.debugDescription.split(separator: "\n") where line.contains("lider") || line.contains("segment") || line.contains("progress") || line.contains("Long") {
        print("PROBE tree: \(line)")
      }
      XCTFail("no 'level slider' slider")
      return
    }
    for _ in 0..<4 where !slider.isHittable { app.swipeUp() }
    let resizing = app.descendants(matching: .any)["resizing segments"]
    let progress = app.descendants(matching: .any)["linear progress"]
    print("PROBE start: level='\(label(containing: "level:"))' slider=\(value(slider)) progress=\(value(progress)) progressFrame=\(progress.frame)")
    slider.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)).tap()
    sleep(1)
    print("PROBE after adjust: level='\(label(containing: "level:"))' slider=\(value(slider)) progress=\(value(progress))")
    let disabledSlider = app.descendants(matching: .any)["disabled slider"]
    print("PROBE disabled slider enabled=\(disabledSlider.isEnabled) value=\(value(disabledSlider))")

    print("PROBE segments before: '\(label(containing: "segment:"))' resizingFrame=\(resizing.frame)")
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
    app.activate()
    let controlled = app.descendants(matching: .any)["accept checkbox"]
    XCTAssertTrue(controlled.waitForExistence(timeout: 20), "the Controls screen did not show")
    for _ in 0..<6 where !app.descendants(matching: .any)["growing checkbox"].isHittable { app.swipeUp() }
    let growing = app.descendants(matching: .any)["growing checkbox"]
    let report = { (step: String) in
      print("PROBE \(step): accept=\(self.value(controlled)) text='\(self.label(containing: "accepted:"))' growing=\(self.value(growing)) growingFrame=\(growing.frame)")
    }
    report("start")
    controlled.tap()
    sleep(1)
    report("after accept tap")
    growing.tap()
    sleep(1)
    report("after growing tap")
    let disabled = app.descendants(matching: .any)["disabled checkbox"]
    print("PROBE disabled before=\(value(disabled)) enabled=\(disabled.isEnabled)")
    disabled.tap()
    sleep(1)
    print("PROBE disabled after=\(value(disabled))")
    let square = app.descendants(matching: .any)["square checkbox"]
    print("PROBE square before=\(value(square)) frame=\(square.frame)")
    square.tap()
    sleep(1)
    print("PROBE square after=\(value(square))")
  }

  func testTextField() throws {
    app.activate()
    let name = app.textFields["name field"]
    XCTAssertTrue(name.waitForExistence(timeout: 20), "the Controls screen did not show")
    for _ in 0..<8 where !app.descendants(matching: .any)["readonly field"].isHittable { app.swipeUp() }
    let notes = app.textViews["notes field"]
    let short = app.textFields["short field"]
    print("PROBE start: '\(label(containing: "name:"))' notesFrame=\(notes.frame) keyboard=\(app.keyboards.count)")

    app.staticTexts["Focus the name field"].tap()
    sleep(1)
    print("PROBE after focus button: '\(label(containing: "name:"))' keyboard=\(app.keyboards.count)")
    name.typeText("hello\n")
    sleep(1)
    print("PROBE after typing: '\(label(containing: "name:"))' field=\(value(name)) keyboard=\(app.keyboards.count)")

    short.tap()
    short.typeText("abcdefgh")
    sleep(1)
    print("PROBE short field=\(value(short))")

    notes.tap()
    notes.typeText("one\ntwo\nthree\nfour")
    sleep(1)
    print("PROBE notes after typing: frame=\(notes.frame) value=\(value(notes).replacingOccurrences(of: "\n", with: "|"))")
    let readonly = app.descendants(matching: .any)["readonly field"]
    print("PROBE readonly frame=\(readonly.frame) value=\(value(readonly))")
  }

  func testPicker() throws {
    app.activate()
    let fruit = app.descendants(matching: .any)["fruit picker"]
    XCTAssertTrue(fruit.waitForExistence(timeout: 20), "the Controls screen did not show")
    for _ in 0..<12 where !app.descendants(matching: .any)["day picker"].isHittable { app.swipeUp() }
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
    if small.exists { small.tap() }
    sleep(1)
    print("PROBE radio after tap: small selected=\(small.exists && small.isSelected)")
    let day = app.descendants(matching: .any)["day picker"]
    print("PROBE wheel type=\(day.elementType.rawValue) frame=\(day.frame) value=\(value(day))")
  }
}
