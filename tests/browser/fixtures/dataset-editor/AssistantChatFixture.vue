<script setup>
import { ref } from "vue";
import AssistantConversationPanel from "@/components/assistant/AssistantConversationPanel.vue";

const turns = ref([
  { questionId: "one", question: "第一条提问", answer: "第一条回答" },
]);
window.updateAssistantReply = (update) => {
  Object.assign(turns.value.at(-1), update);
};
const input = ref("");
const send = () => {
  turns.value.push({
    questionId: String(turns.value.length + 1),
    question: input.value,
    answer: "第二条回答",
  });
  input.value = "";
};
</script>

<template>
  <AssistantConversationPanel
    title="问答"
    :turns="turns"
    :disabled="turns.at(-1).running"
    v-model="input"
    @send="send"
  >
    <template #notice>
      <details v-if="turns.at(-1).detail">
        <summary>展开详情</summary>
        <pre>{{ turns.at(-1).detail }}</pre>
      </details>
    </template>
  </AssistantConversationPanel>
</template>
