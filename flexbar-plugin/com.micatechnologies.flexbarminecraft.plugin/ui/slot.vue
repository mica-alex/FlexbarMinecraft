<template>
  <v-container>
    <v-row>
      <v-col cols="12">
        <v-text-field v-model.number="slot" type="number" min="0" max="35"
          :label="$t('Slot.UI.Slot')" hide-details outlined></v-text-field>
      </v-col>
    </v-row>
  </v-container>
</template>

<script>
export default {
  props: {
    modelValue: {
      type: Object,
      required: true,
    },
  },
  emits: ['update:modelValue'],
  computed: {
    slot: {
      get() {
        return Number(this.modelValue.data.slot) || 0
      },
      set(v) {
        this.modelValue.data.slot = Math.max(0, Math.min(35, Math.floor(Number(v)) || 0))
      },
    },
  },
  created() {
    if (this.modelValue.data.slot == null) this.modelValue.data.slot = 0
  },
};
</script>

<style scoped></style>
