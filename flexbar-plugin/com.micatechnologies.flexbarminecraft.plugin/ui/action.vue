<template>
  <v-container>
    <v-row>
      <v-col cols="12">
        <v-select v-model="modelValue.data.actionType" :items="types" item-title="title" item-value="value"
          :label="$t('Action.UI.Type')" hide-details outlined></v-select>
      </v-col>
      <v-col cols="12" v-if="modelValue.data.actionType === 'command'">
        <v-text-field v-model="modelValue.data.command" :label="$t('Action.UI.Command')"
          :hint="$t('Action.UI.CommandHint')" persistent-hint outlined></v-text-field>
      </v-col>
      <v-col cols="12" v-if="modelValue.data.actionType === 'key'">
        <v-select v-model="keyChoice" :items="keys" item-title="title" item-value="value"
          :label="$t('Action.UI.Key')" hide-details outlined></v-select>
      </v-col>
      <v-col cols="12" v-if="modelValue.data.actionType === 'key' && keyChoice === 'custom'">
        <v-text-field v-model="modelValue.data.key" :label="$t('Action.UI.CustomKey')"
          :hint="$t('Action.UI.CustomKeyHint')" persistent-hint outlined></v-text-field>
      </v-col>
      <v-col cols="12" v-if="modelValue.data.actionType === 'hotbar'">
        <v-text-field v-model.number="slotOneBased" type="number" min="1" max="9"
          :label="$t('Action.UI.Slot')" hide-details outlined></v-text-field>
      </v-col>
      <v-col cols="12" v-if="modelValue.data.actionType === 'scroll'">
        <v-select v-model="modelValue.data.delta" :items="deltas" item-title="title" item-value="value"
          :label="$t('Action.UI.Delta')" hide-details outlined></v-select>
      </v-col>
      <v-col cols="12">
        <v-text-field v-model="modelValue.data.label" :label="$t('Action.UI.Label')" hide-details outlined></v-text-field>
      </v-col>
    </v-row>
  </v-container>
</template>

<script>
const NAMED = ['togglePerspective', 'screenshot', 'hideGui', 'inventory', 'chat', 'drop', 'swapHands']

export default {
  props: {
    modelValue: {
      type: Object,
      required: true,
    },
  },
  emits: ['update:modelValue'],
  data() {
    const k = this.modelValue.data.key
    return { keyChoice: !k || NAMED.includes(k) ? (k || 'togglePerspective') : 'custom' }
  },
  computed: {
    types() {
      return ['command', 'key', 'hotbar', 'scroll'].map(v => ({ value: v, title: this.$t('Action.Types.' + v) }))
    },
    keys() {
      return NAMED.concat(['custom']).map(v => ({ value: v, title: this.$t('Action.Keys.' + v) }))
    },
    deltas() {
      return [{ value: 1, title: this.$t('Action.Deltas.next') }, { value: -1, title: this.$t('Action.Deltas.prev') }]
    },
    slotOneBased: {
      get() {
        return (Number(this.modelValue.data.slot) || 0) + 1
      },
      set(v) {
        const n = Math.max(1, Math.min(9, Math.floor(Number(v)) || 1))
        this.modelValue.data.slot = n - 1
      },
    },
  },
  watch: {
    keyChoice(v) {
      if (v !== 'custom') this.modelValue.data.key = v
      else if (NAMED.includes(this.modelValue.data.key)) this.modelValue.data.key = ''
    },
  },
  created() {
    const d = this.modelValue.data
    if (!d.actionType) d.actionType = 'command'
    if (d.command == null) d.command = ''
    if (d.key == null) d.key = 'togglePerspective'
    if (d.slot == null) d.slot = 0
    if (d.delta == null) d.delta = 1
    if (d.label == null) d.label = ''
  },
};
</script>

<style scoped></style>
