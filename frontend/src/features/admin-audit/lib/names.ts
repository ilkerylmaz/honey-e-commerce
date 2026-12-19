import type { TFunction } from 'i18next';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import { formatPrice } from '@/shared/lib/money';

/*
 * The log holds names the backend modules chose: of actions, entity types, fields and states. One
 * without a text here is shown as it is (spec F5 §9), so a new one never breaks the page.
 */

const texts = trAdmin.adminAudit;

const has = <T extends object>(names: T, code: string): code is Extract<keyof T, string> =>
  Object.hasOwn(names, code);

type Action = keyof typeof texts.action;

/** The actions there are so far, as the filter offers them. */
export const ACTION_GROUPS: { entityType: keyof typeof texts.entityType; actions: Action[] }[] = [
  {
    entityType: 'ORDER',
    actions: [
      'ORDER_PREPARING',
      'ORDER_SHIPPED',
      'ORDER_SHIPMENT_CORRECTED',
      'ORDER_DELIVERED',
      'ORDER_CANCELLED',
      'ORDER_REFUNDED',
      'REFUND_STARTED',
      'REFUND_FAILED',
      'REFUND_RETRIED',
      'REFUND_RESOLVED',
    ],
  },
  {
    entityType: 'PRODUCT',
    actions: [
      'PRODUCT_CREATED',
      'PRODUCT_UPDATED',
      'PRODUCT_ACTIVATED',
      'PRODUCT_DEACTIVATED',
      'IMAGE_REORDERED',
    ],
  },
  {
    entityType: 'VARIANT',
    actions: ['VARIANT_CREATED', 'VARIANT_UPDATED', 'VARIANT_STOCK_CHANGED'],
  },
  { entityType: 'IMAGE', actions: ['IMAGE_ADDED', 'IMAGE_UPDATED', 'IMAGE_DELETED'] },
  {
    entityType: 'CATEGORY',
    actions: ['CATEGORY_CREATED', 'CATEGORY_UPDATED', 'CATEGORY_DELETED'],
  },
  {
    entityType: 'USER',
    actions: ['USER_BANNED', 'USER_UNBANNED', 'ADMIN_ROLE_GRANTED', 'ADMIN_ROLE_REVOKED'],
  },
  { entityType: 'SHIPPING_SETTINGS', actions: ['SHIPPING_SETTINGS_CHANGED'] },
];

export const ENTITY_TYPES = ACTION_GROUPS.map((group) => group.entityType);

export const isKnownAction = (code: string): boolean => has(texts.action, code);

export const isKnownEntityType = (code: string): boolean => has(texts.entityType, code);

export const actionName = (t: TFunction, code: string): string =>
  has(texts.action, code) ? t(`adminAudit.action.${code}`) : code;

export const entityTypeName = (t: TFunction, code: string): string =>
  has(texts.entityType, code) ? t(`adminAudit.entityType.${code}`) : code;

export const fieldName = (t: TFunction, code: string): string =>
  has(texts.field, code) ? t(`adminAudit.field.${code}`) : code;

const MONEY = ['price', 'compareAtPrice', 'amount', 'flatFee', 'freeThreshold'];

/** A value of a log as text. `entityType` tells an order's state from an account's. */
export function valueText(t: TFunction, entityType: string, field: string, value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return t('adminAudit.emptyValue');
  }
  if (typeof value === 'boolean') {
    return t(value ? 'adminAudit.yes' : 'adminAudit.no');
  }
  if (Array.isArray(value)) {
    return value.length === 0
      ? t('adminAudit.emptyValue')
      : value.map((entry: unknown) => valueText(t, entityType, field, entry)).join('\n');
  }
  if (typeof value === 'object') {
    return JSON.stringify(value);
  }
  return codeText(t, entityType, field, String(value));
}

function codeText(t: TFunction, entityType: string, field: string, value: string): string {
  if (MONEY.includes(field) && /^\d+(\.\d+)?$/.test(value)) {
    return formatPrice(value);
  }
  switch (field) {
    case 'status':
      if (entityType === 'ORDER' && has(tr.order.status, value)) {
        return t(`order.status.${value}`);
      }
      if (entityType === 'USER' && has(trAdmin.adminUsers.status, value)) {
        return t(`adminUsers.status.${value}`);
      }
      return value;
    case 'roles':
      return has(trAdmin.adminUsers.role, value) ? t(`adminUsers.role.${value}`) : value;
    case 'refundStatus':
      return has(trAdmin.adminOrders.refund.status, value)
        ? t(`adminOrders.refund.status.${value}`)
        : value;
    case 'failureCode':
      return has(trAdmin.adminOrders.refund.failure, value)
        ? t(`adminOrders.refund.failure.${value}`)
        : value;
    case 'purpose':
      return has(texts.purpose, value) ? t(`adminAudit.purpose.${value}`) : value;
    case 'method':
      return has(texts.method, value) ? t(`adminAudit.method.${value}`) : value;
    case 'productType':
      return has(tr.product.type, value) ? t(`product.type.${value}`) : value;
    case 'packaging':
      return has(tr.product.packaging, value) ? t(`product.packaging.${value}`) : value;
    default:
      return value;
  }
}
