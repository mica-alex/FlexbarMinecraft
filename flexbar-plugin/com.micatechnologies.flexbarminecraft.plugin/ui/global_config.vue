<template>
  <v-container>
    <v-card prepend-icon="mdi-minecraft" :title="$t('Config.Title')">
      <v-card-text>
        <v-row>
          <v-col cols="12">
            <v-text-field v-model.number="modelValue.config.port" type="number" min="1024" max="65535"
              :label="$t('Config.Port')" :hint="$t('Config.PortHint')" persistent-hint outlined></v-text-field>
          </v-col>
        </v-row>
      </v-card-text>
      <v-card-actions>
        <v-spacer></v-spacer>
        <v-btn variant="text" icon @click="saveConfig">
          <v-icon>mdi-check-circle-outline</v-icon>
        </v-btn>
      </v-card-actions>
    </v-card>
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
  created() {
    const c = this.modelValue.config
    if (!c.port) c.port = 47110
  },
  methods: {
    saveConfig() {
      const c = this.modelValue.config
      const p = Math.floor(Number(c.port))
      c.port = p >= 1024 && p <= 65535 ? p : 47110
      this.$fd.setConfig(c)
      this.$fd.showSnackbarMessage('success', this.$t('Config.Saved'))
    },
  },
};
</script>

<style scoped></style>
