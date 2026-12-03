// A screen for NitroUI's example app that exercises the @nitro-native-controls packages.
// nitro-ui/scripts/sync-to-nitro-ui.sh copies it in; it is not part of a package.
import { type ReactNode, useMemo, useRef, useState } from 'react'
import { ScrollView, ScrollViewContent, TapGestureRecognizer, View, useSafeAreaInsets } from 'nitro-ui-renderer'
import { Checkbox } from '@nitro-native-controls/checkbox'
import { ContextMenu } from '@nitro-native-controls/context-menu'
import { DatePicker } from '@nitro-native-controls/date-picker'
import { AlertDialog, ConfirmationDialog } from '@nitro-native-controls/dialog'
import { Menu } from '@nitro-native-controls/menu'
import { Picker } from '@nitro-native-controls/picker'
import { Progress } from '@nitro-native-controls/progress'
import { SegmentedControl } from '@nitro-native-controls/segmented-control'
import { Slider } from '@nitro-native-controls/slider'
import { Switch } from '@nitro-native-controls/switch'
import { TextField, type TextFieldRef } from '@nitro-native-controls/text-field'
import { Text } from './Text'

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 16 }}>
      <Text fontSize={15} layout={{ flex: 1 }}>{label}</Text>
      {children}
    </View>
  )
}

export function ControlsScreen() {
  const insets = useSafeAreaInsets()
  const [on, setOn] = useState(false)
  const [changes, setChanges] = useState(0)
  const [level, setLevel] = useState(0.25)
  const [segment, setSegment] = useState(0)
  const longOptions = segment === 2
  const [accepted, setAccepted] = useState(false)
  const [grown, setGrown] = useState(false)
  const [name, setName] = useState('')
  const [nameFocused, setNameFocused] = useState(false)
  const [submitted, setSubmitted] = useState('')
  const [styledSubmitted, setStyledSubmitted] = useState('')
  const [fruit, setFruit] = useState(1)
  const [when, setWhen] = useState(() => new Date(2026, 11, 2, 9, 30))
  const [menuPick, setMenuPick] = useState('none')
  const [menuOpen, setMenuOpen] = useState(false)
  const [sortBy, setSortBy] = useState('name')
  const [contextPick, setContextPick] = useState('none')
  const [contextOpen, setContextOpen] = useState(false)
  const [cardTaps, setCardTaps] = useState(0)
  const [alertUp, setAlertUp] = useState(false)
  const [sheetUp, setSheetUp] = useState(false)
  const [dialogResult, setDialogResult] = useState('none')
  const openAlert = useMemo(() => {
    const gesture = new TapGestureRecognizer()
    gesture.onTap = () => setAlertUp(true)
    return [gesture]
  }, [])
  const openSheet = useMemo(() => {
    const gesture = new TapGestureRecognizer()
    gesture.onTap = () => setSheetUp(true)
    return [gesture]
  }, [])
  const countCardTap = useMemo(() => {
    const gesture = new TapGestureRecognizer()
    gesture.onTap = () => setCardTaps((taps) => taps + 1)
    return [gesture]
  }, [])
  const nameField = useRef<TextFieldRef>(null)
  const focusName = useMemo(() => {
    const gesture = new TapGestureRecognizer()
    gesture.onTap = () => nameField.current?.focus()
    return [gesture]
  }, [])

  return (
    <ScrollView layout={{ flex: 1 }} contentInsetAdjustmentBehavior="never">
      <ScrollViewContent layout={{ padding: 20, paddingTop: insets.top + 20, paddingBottom: insets.bottom + 20 }}>
        <Text fontSize={13} color="gray">nitro-native-controls · Switch</Text>
        <Row label={`controlled: ${on ? 'on' : 'off'} (${changes} changes)`}>
          <Switch
            value={on}
            onValueChange={(next) => {
              setOn(next)
              setChanges((count) => count + 1)
            }}
            accessibilityLabel="controlled switch"
          />
        </Row>
        <Row label="uncontrolled, defaultValue false">
          <Switch accessibilityLabel="uncontrolled off" />
        </Row>
        <Row label="uncontrolled, defaultValue true">
          <Switch defaultValue accessibilityLabel="uncontrolled on" />
        </Row>
        <Row label="rejects every change">
          <Switch value={false} onValueChange={() => {}} accessibilityLabel="rejecting switch" />
        </Row>
        <Row label="disabled">
          <Switch defaultValue disabled accessibilityLabel="disabled switch" />
        </Row>
        <Row label="tintColor #7c3aed">
          <Switch defaultValue tintColor="#7c3aed" accessibilityLabel="tinted switch" />
        </Row>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 24 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <Switch defaultValue accessibilityLabel="sized switch" />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <Text fontSize={13} color="gray" layout={{ marginLeft: 8, flex: 1 }}>red bars touch the switch's measured box</Text>
        </View>

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Progress</Text>
        <Progress value={level} accessibilityLabel="linear progress" layout={{ marginTop: 12 }} />
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 12 }}>
          <Progress variant="circular" accessibilityLabel="circular progress" />
          <Progress variant="circular" value={level} tintColor="#7c3aed" accessibilityLabel="circular determinate" layout={{ marginLeft: 16 }} />
          <Text fontSize={13} color="gray" layout={{ marginLeft: 12, flex: 1 }}>indeterminate, then determinate</Text>
        </View>

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Slider (drives the progress)</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`level: ${level.toFixed(2)}`}</Text>
        <Slider value={level} onValueChange={setLevel} step={0.25} accessibilityLabel="level slider" layout={{ marginTop: 8 }} />
        <Slider defaultValue={0.5} disabled accessibilityLabel="disabled slider" layout={{ marginTop: 8 }} />

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>SegmentedControl</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`segment: ${segment}`}</Text>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 8 }}>
          <SegmentedControl
            options={['One', 'Two', 'Long labels']}
            selectedIndex={segment}
            onChange={({ index }) => setSegment(index)}
            accessibilityLabel="segments"
          />
        </View>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 12 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <SegmentedControl
            options={longOptions ? ['A much longer first label', 'B'] : ['A', 'B']}
            accessibilityLabel="resizing segments"
          />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
        </View>

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Checkbox</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`accepted: ${accepted}`}</Text>
        <Checkbox checked={accepted} onCheckedChange={setAccepted} label="Accept the terms" accessibilityLabel="accept checkbox" layout={{ marginTop: 8 }} />
        <Checkbox defaultChecked iosStyle="square" label="Square, uncontrolled" accessibilityLabel="square checkbox" layout={{ marginTop: 8 }} />
        <Checkbox checked indeterminate label="Indeterminate (Android)" accessibilityLabel="indeterminate checkbox" tintColor="#7c3aed" layout={{ marginTop: 8 }} />
        <Checkbox defaultChecked disabled label="Disabled" accessibilityLabel="disabled checkbox" layout={{ marginTop: 8 }} />
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 12 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <Checkbox
            checked={grown}
            onCheckedChange={setGrown}
            label={grown ? 'Checked, with a much longer label' : 'Grow'}
            accessibilityLabel="growing checkbox"
          />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
        </View>

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>TextField</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`name: '${name}' focused: ${nameFocused} submitted: '${submitted}'`}</Text>
        <TextField
          ref={nameField}
          value={name}
          onChangeText={setName}
          onFocus={() => setNameFocused(true)}
          onBlur={() => setNameFocused(false)}
          onSubmitEditing={setSubmitted}
          placeholder="Name"
          returnKeyType="done"
          autoCorrect={false}
          accessibilityLabel="name field"
          layout={{ marginTop: 8 }}
        />
        <View
          gestureRecognizers={focusName}
          style={{ background: '#e0e7ff', cornerRadius: 8 }}
          layout={{ marginTop: 8, padding: 10, alignSelf: 'flex-start' }}
        >
          <Text fontSize={15}>Focus the name field</Text>
        </View>
        <TextField maxLength={5} placeholder="At most 5 characters" accessibilityLabel="short field" layout={{ marginTop: 8 }} />
        <TextField secureTextEntry placeholder="Password" accessibilityLabel="password field" layout={{ marginTop: 8 }} />
        <TextField multiline placeholder="Multiline: grows as you type" accessibilityLabel="notes field" layout={{ marginTop: 8 }} />
        <View style={{ background: '#e5484d' }} layout={{ height: 6, marginTop: 0 }} />
        <TextField editable={false} defaultValue="Not editable" accessibilityLabel="readonly field" layout={{ marginTop: 8 }} />
        <Text fontSize={15} layout={{ marginTop: 16 }}>{`styled submitted: '${styledSubmitted}'`}</Text>
        <TextField
          placeholder="Styled: 22pt bold, centred"
          placeholderTextColor="#f97316"
          color="#2563eb"
          fontSize={22}
          fontWeight="bold"
          textAlign="center"
          autoComplete="email"
          keyboardType="email-address"
          autoCapitalize="none"
          enterKeyHint="send"
          submitBehavior="submit"
          onSubmitEditing={setStyledSubmitted}
          accessibilityLabel="styled field"
          layout={{ marginTop: 8 }}
        />
        <TextField
          multiline
          submitBehavior="blurAndSubmit"
          returnKeyType="done"
          placeholder="Multiline that submits on return"
          onSubmitEditing={setStyledSubmitted}
          accessibilityLabel="multiline submit field"
          layout={{ marginTop: 8 }}
        />

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Picker</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`fruit: ${fruit}`}</Text>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 8 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <Picker
            options={['Apple', 'Banana', 'A very long cherry name']}
            selectedIndex={fruit}
            onChange={({ index }) => setFruit(index)}
            label="Fruit"
            accessibilityLabel="fruit picker"
          />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
        </View>
        <Picker options={['Small', 'Medium', 'Large']} defaultSelectedIndex={2} variant="radio" label="Size" accessibilityLabel="size picker" layout={{ marginTop: 12 }} />
        <Picker options={['Mon', 'Tue', 'Wed', 'Thu', 'Fri']} variant="wheel" label="Day" accessibilityLabel="day picker" layout={{ marginTop: 12 }} />

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>DatePicker</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`when: ${when.toISOString().slice(0, 16)}`}</Text>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 8 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <DatePicker value={when} onChange={setWhen} accessibilityLabel="compact date" />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
        </View>
        <DatePicker value={when} onChange={setWhen} mode="time" accessibilityLabel="compact time" layout={{ marginTop: 8, alignSelf: 'flex-start' }} />
        <DatePicker value={when} onChange={setWhen} variant="inline" accessibilityLabel="inline date" layout={{ marginTop: 12 }} />

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Menu</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`picked: ${menuPick} open: ${menuOpen} sort: ${sortBy}`}</Text>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 8 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <Menu
            title="Actions"
            accessibilityLabel="actions menu"
            onSelect={(id) => {
              if (id.startsWith('sort-')) setSortBy(id.slice(5))
              else setMenuPick(id)
            }}
            onOpen={() => setMenuOpen(true)}
            onClose={() => setMenuOpen(false)}
            group={{
              actions: [
                { id: 'copy', title: 'Copy', systemImage: 'doc.on.doc' },
                { id: 'share', title: 'Share', subtitle: 'With someone nearby', systemImage: 'square.and.arrow.up' },
                {
                  id: 'sort',
                  title: 'Sort by',
                  items: [
                    { id: 'sort-name', title: 'Name', checked: sortBy === 'name' },
                    { id: 'sort-date', title: 'Date', checked: sortBy === 'date' },
                  ],
                },
              ],
              sections: [{ id: 'danger', title: 'Danger', items: [{ id: 'delete', title: 'Delete', destructive: true, systemImage: 'trash' }] }],
            }}
          />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
        </View>
        <Menu
          title="Save"
          variant="tonal"
          accessibilityLabel="split menu"
          primaryAction={() => setMenuPick('save (primary)')}
          onSelect={setMenuPick}
          group={{ actions: [{ id: 'save-as', title: 'Save as…' }, { id: 'save-copy', title: 'Save a copy' }] }}
          layout={{ marginTop: 12, alignSelf: 'flex-start' }}
        />

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>ContextMenu</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`picked: ${contextPick} open: ${contextOpen} taps: ${cardTaps}`}</Text>
        <ContextMenu
          title="Photo"
          onSelect={setContextPick}
          onOpen={() => setContextOpen(true)}
          onClose={() => setContextOpen(false)}
          group={{
            actions: [
              { id: 'favorite', title: 'Favorite', systemImage: 'heart' },
              { id: 'duplicate', title: 'Duplicate', systemImage: 'plus.square.on.square' },
            ],
            sections: [{ id: 'more', items: [{ id: 'remove', title: 'Remove', destructive: true, systemImage: 'trash' }] }],
          }}
          style={{ background: '#e0e7ff', cornerRadius: 16 }}
          layout={{ marginTop: 8, padding: 24 }}
        >
          <View gestureRecognizers={countCardTap}>
            <Text fontSize={17}>Long-press this card</Text>
            <Text fontSize={13} color="gray" layout={{ marginTop: 4 }}>A tap counts; a long press opens the menu instead.</Text>
          </View>
        </ContextMenu>

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Dialogs</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`alert: ${alertUp} sheet: ${sheetUp} result: ${dialogResult}`}</Text>
        <View layout={{ flexDirection: 'row', marginTop: 8 }}>
          <View gestureRecognizers={openAlert} style={{ background: '#e0e7ff', cornerRadius: 8 }} layout={{ padding: 10 }}>
            <Text fontSize={15}>Show alert</Text>
          </View>
          <View gestureRecognizers={openSheet} style={{ background: '#e0e7ff', cornerRadius: 8 }} layout={{ padding: 10, marginLeft: 12 }}>
            <Text fontSize={15}>Show sheet</Text>
          </View>
        </View>
        <AlertDialog
          isPresented={alertUp}
          onIsPresentedChange={setAlertUp}
          title="Discard draft?"
          message="Your changes will be lost."
          onAction={setDialogResult}
          actions={[
            { id: 'cancel', title: 'Keep editing', role: 'cancel' },
            { id: 'discard', title: 'Discard', role: 'destructive' },
          ]}
        />
        <ConfirmationDialog
          isPresented={sheetUp}
          onIsPresentedChange={setSheetUp}
          title="Share photo"
          titleVisibility="visible"
          onAction={setDialogResult}
          actions={[
            { id: 'messages', title: 'Messages' },
            { id: 'mail', title: 'Mail' },
            { id: 'delete', title: 'Delete', role: 'destructive' },
          ]}
        />
        <View layout={{ height: 320 }} />
      </ScrollViewContent>
    </ScrollView>
  )
}
