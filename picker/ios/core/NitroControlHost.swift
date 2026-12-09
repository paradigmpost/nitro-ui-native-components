// Hosts one component's SwiftUI content inside a NitroUI view, and measures it for NitroUI's
// layout. The model and content are shared with react-native-nitro-ui (`shared/apple`).

import NitroLayout
import NitroUIRenderer
import Combine
import SwiftUI
import UIKit

/// How a control decides its size: `intrinsic` asks what it wants unbounded, `fillWidth` takes the
/// width layout offers and asks for the height that width implies (a Slider, a text field).
enum NitroControlSizing {
  case intrinsic
  case fillWidth
}

final class NitroControlHost<Content: NitroUIContent>: UIView {
  let model: Content.Model
  /// Presenting controls (menus, pickers, dialogs) need the hosting controller in the view
  /// controller hierarchy. A plain control is cheaper without it.
  var needsContainment = false
  var sizing: NitroControlSizing = .intrinsic
  /// Marks the owning view's layout node dirty. Set by the view once its node exists.
  var markLayoutDirty: () -> Void = {}

  private let hostingController: UIHostingController<NitroUiRoot<Content>>
  private let hostedView: UIView
  private var hasCommitted = false
  private var updatePending = false
  private weak var containerViewController: UIViewController?

  init(model: Content.Model) {
    let controller = UIHostingController(rootView: NitroUiRoot<Content>(model: model))
    guard let hosted = controller.view else {
      fatalError("@nitro-ui-native-components/picker: UIHostingController has no view")
    }
    self.model = model
    hostingController = controller
    hostedView = hosted
    super.init(frame: .zero)
    backgroundColor = .clear
    hosted.backgroundColor = .clear
    // A hosting controller must not reserve safe area for the control. `NitroUiRoot` covers
    // systems before iOS 16.4.
    if #available(iOS 16.4, *) {
      controller.safeAreaRegions = []
    }
    addSubview(hosted)
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) {
    fatalError("@nitro-ui-native-components/picker: NitroControlHost cannot be built from a nib")
  }

  override func layoutSubviews() {
    super.layoutSubviews()
    guard hostedView.frame != bounds else { return }
    hostedView.frame = bounds
    // A new box can give the content another fitting size.
    recheckSize()
  }

  /// Called when the host enters (`true`) or leaves (`false`) a window. NitroUI tells a view nothing
  /// when it is removed, so leaving the window is where presentations are closed.
  var onWindowChange: ((Bool) -> Void)?

  override func didMoveToWindow() {
    super.didMoveToWindow()
    if window != nil {
      attachToContainerIfNeeded()
      recheckSize()
    } else {
      detachFromContainer()
    }
    onWindowChange?(window != nil)
  }

  // MARK: - Updating

  /// Applies a batch of prop changes. Called once per React commit, from `afterUpdate()`.
  func commit() {
    // The first commit must not animate, so a control does not slide into its initial value.
    if hasCommitted {
      model.objectWillChange.send()
    } else {
      var transaction = Transaction()
      transaction.disablesAnimations = true
      withTransaction(transaction) {
        model.objectWillChange.send()
      }
      hasCommitted = true
    }
    updatePending = true
  }

  /// A prop changed the control's size: layout must measure it again. The commit that carries the
  /// prop runs layout, so marking the node dirty is enough.
  func noteSizeMayHaveChanged() {
    markLayoutDirty()
  }

  /// Asks JS for a commit, which runs layout. Set from the view's `onNativeSizeChange`.
  var onSizeChange: (() -> Void)?

  /// The size may have changed outside a commit, as a multiline field's does while typing: mark
  /// the node dirty and ask JS for a layout. Inside a commit, `noteSizeMayHaveChanged()` is enough.
  func requestRelayout() {
    markLayoutDirty()
    onSizeChange?()
  }

  // MARK: - Measuring

  /// The control's size for NitroUI's layout, which calls this synchronously on the main thread.
  /// The last constraints NitroUI measured with, and the size given back, for `recheckSize()`.
  private var lastOffer: (width: Float, widthMode: NLConstraintMode, height: Float, heightMode: NLConstraintMode)?
  private var lastMeasured: NLSize?
  private var recheckPending = false

  func measure(width: Float, widthMode: NLConstraintMode, height: Float, heightMode: NLConstraintMode) -> NLSize {
    let size = measureContent(width: width, widthMode: widthMode, height: height, heightMode: heightMode)
    lastOffer = (width, widthMode, height, heightMode)
    lastMeasured = size
    return size
  }

  /// Some content settles at another size once it is laid out in its box and in a window (a
  /// graphical `DatePicker` does), with nothing in NitroUI to notice. Measure again on the next turn
  /// with the last constraints, and ask for a layout if the answer moved. A size that holds asks
  /// for nothing, so this settles.
  private func recheckSize() {
    guard !recheckPending, lastOffer != nil else { return }
    recheckPending = true
    DispatchQueue.main.async { [weak self] in
      guard let self else { return }
      self.recheckPending = false
      guard self.window != nil, let offer = self.lastOffer, let before = self.lastMeasured else { return }
      let after = self.measureContent(
        width: offer.width, widthMode: offer.widthMode, height: offer.height, heightMode: offer.heightMode)
      if abs(after.width - before.width) > 0.5 || abs(after.height - before.height) > 0.5 {
        self.requestRelayout()
      }
    }
  }

  private func measureContent(width: Float, widthMode: NLConstraintMode, height: Float, heightMode: NLConstraintMode) -> NLSize {
    // A `send()` may not have rendered yet. Laying the hosted view out makes SwiftUI apply it, so
    // the size is the new content's.
    if updatePending {
      updatePending = false
      hostedView.layoutIfNeeded()
    }
    let offeredWidth = widthMode == NLMeasureUndefined ? CGFloat.infinity : CGFloat(width)
    let proposal: CGSize
    switch sizing {
    case .intrinsic:
      proposal = CGSize(width: CGFloat.infinity, height: CGFloat.infinity)
    case .fillWidth:
      proposal = CGSize(width: offeredWidth, height: CGFloat.infinity)
    }
    let fitting = hostingController.sizeThatFits(in: proposal)
    var measuredWidth = Float(fitting.width)
    var measuredHeight = Float(fitting.height)
    if sizing == .fillWidth, widthMode != NLMeasureUndefined {
      measuredWidth = width
    }
    if widthMode == NLMeasureExactly {
      measuredWidth = width
    } else if widthMode == NLMeasureAtMost {
      measuredWidth = min(measuredWidth, width)
    }
    if heightMode == NLMeasureExactly {
      measuredHeight = height
    } else if heightMode == NLMeasureAtMost {
      measuredHeight = min(measuredHeight, height)
    }
    return NLSize(width: measuredWidth, height: measuredHeight)
  }

  // MARK: - View controller containment

  private func attachToContainerIfNeeded() {
    guard needsContainment, containerViewController == nil, let parent = findContainerViewController() else {
      return
    }
    parent.addChild(hostingController)
    hostingController.didMove(toParent: parent)
    containerViewController = parent
  }

  private func detachFromContainer() {
    guard containerViewController != nil else {
      return
    }
    hostingController.willMove(toParent: nil)
    hostingController.removeFromParent()
    containerViewController = nil
  }

  /// The view controller this host is contained in, or `nil` without `needsContainment`.
  var containingViewController: UIViewController? {
    containerViewController
  }

  /// The nearest view controller up the responder chain. Navigation and tab controllers are skipped
  /// because they cannot host a presentation cleanly.
  private func findContainerViewController() -> UIViewController? {
    var responder: UIResponder? = next
    while let current = responder {
      if let controller = current as? UIViewController,
        !(controller is UINavigationController), !(controller is UITabBarController)
      {
        return controller
      }
      responder = current.next
    }
    return nil
  }
}

/// Connects a host's `measure` to a layout node through NitroLayout's C API.
/// `LayoutNode.init(measure:)` does the same, but it is internal to the renderer.
final class NitroControlMeasure {
  private let measure: (Float, NLConstraintMode, Float, NLConstraintMode) -> NLSize

  init(node: borrowing LayoutNode, measure: @escaping (Float, NLConstraintMode, Float, NLConstraintMode) -> NLSize) {
    self.measure = measure
    // The view owns both the node and this object, so the pointer outlives every callback.
    let pointer = Unmanaged.passUnretained(self).toOpaque()
    NLSetMeasureCallback(node.ref, pointer) { pointer, width, widthMode, height, heightMode in
      guard let pointer else { fatalError("@nitro-ui-native-components/picker: missing measure context") }
      let context = Unmanaged<NitroControlMeasure>.fromOpaque(pointer).takeUnretainedValue()
      return context.measure(width, widthMode, height, heightMode)
    }
  }
}
