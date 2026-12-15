package com.kovan.shop.cart.api;

import com.kovan.shop.cart.api.dto.CartItemRequest;
import com.kovan.shop.cart.application.CartProperties;
import com.kovan.shop.cart.domain.CartLine;
import com.kovan.shop.common.domain.FieldValidationException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The request checks that depend on the cart settings (spec F3 §5.3), which an annotation with a constant cannot make.
 * A failure looks like one of Bean Validation, which has already run: 400 VALIDATION_FAILED with the field.
 */
@Component
class CartInput {

    /** errors[].code of a variant that a request names twice. */
    static final String DUPLICATE_VARIANT = "CART_DUPLICATE_VARIANT";

    private static final String MAX = "Max";
    private static final String SIZE = "Size";

    private final CartProperties properties;

    CartInput(CartProperties properties) {
        this.properties = properties;
    }

    CartLine line(CartItemRequest item) {
        checkQuantity("quantity", item.quantity());
        return item.toLine();
    }

    CartLine line(UUID variantId, int quantity) {
        checkQuantity("quantity", quantity);
        return new CartLine(variantId, quantity);
    }

    List<CartLine> lines(List<CartItemRequest> items) {
        if (items.size() > properties.maxLines()) {
            throw new FieldValidationException("items", SIZE);
        }
        Set<UUID> seen = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            CartItemRequest item = items.get(i);
            checkQuantity("items[" + i + "].quantity", item.quantity());
            if (!seen.add(item.variantId())) {
                throw new FieldValidationException("items[" + i + "].variantId", DUPLICATE_VARIANT);
            }
        }
        return items.stream().map(CartItemRequest::toLine).toList();
    }

    private void checkQuantity(String field, int quantity) {
        if (quantity > properties.maxQuantityPerLine()) {
            throw new FieldValidationException(field, MAX);
        }
    }
}
