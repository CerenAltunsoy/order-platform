const money = new Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY' });

export const formatMoney = (value: number) => money.format(value);
