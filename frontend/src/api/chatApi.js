import axiosClient from './axiosClient';

/**
 * API Chatbot tư vấn sản phẩm và bảo trì chỉ mục (G-04).
 */
export const chatApi = {
  sendMessage(message, context) {
    return axiosClient.post('/chat', { message, context });
  },
  getHistory() {
    return axiosClient.get('/chat/history');
  },
  sendFeedback(answerId, correct) {
    return axiosClient.post('/chat/feedback', { answerId, correct });
  },
  reindex() {
    return axiosClient.post('/admin/chatbot/reindex');
  },
};

export default chatApi;
