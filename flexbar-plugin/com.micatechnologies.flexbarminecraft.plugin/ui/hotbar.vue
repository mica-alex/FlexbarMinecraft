<template>
  <v-container>
    <p class="text-medium-emphasis">{{ $t('Info.NoOptions') }}</p>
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
};
</script>

<style scoped></style>
