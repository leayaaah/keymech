import axiosClient from './axiosClient';

export const orderApi = {
  checkout(data) {
    return axiosClient.post('/orders/checkout', data);
  },
  listMine(page) {
    return axiosClient.get('/orders/my', { params: { page, size: 10 } });
  },
  getMine(id) {
    return axiosClient.get(`/orders/my/${encodeURIComponent(id)}`);
  },
  cancelMine(id) {
    return axiosClient.put(`/orders/my/${encodeURIComponent(id)}/cancel`);
  },
  reorder(id) {
    return axiosClient.post(`/orders/my/${encodeURIComponent(id)}/reorder`);
  },
  getPaymentDemoConfig() {
    return axiosClient.get('/config/payment-demo');
  },
  getPaymentRecipient() {
    return axiosClient.get('/orders/payment-recipient');
  },
  simulateBankTransfer(id) {
    return axiosClient.post(`/orders/my/${encodeURIComponent(id)}/simulate-bank-transfer`);
  },
};
