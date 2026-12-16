package com.kovan.shop.payment.api.dto;

import com.kovan.shop.payment.domain.CardRules;
import com.kovan.shop.payment.domain.SensitiveText;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;

/** See {@link ValidCard}. Created by Spring, hence the clock. */
class ValidCardValidator implements ConstraintValidator<ValidCard, StartPaymentRequest> {

    private final Clock clock;

    ValidCardValidator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isValid(StartPaymentRequest card, ConstraintValidatorContext context) {
        context.disableDefaultConstraintViolation();
        boolean number = card.cardNumber() == null
                || CardRules.isNumber(card.cardNumber().reveal())
                || refuse(context, "cardNumber", ValidCard.CARD_NUMBER_INVALID);
        boolean month = card.expireMonth() == null
                || CardRules.isMonth(card.expireMonth().reveal())
                || refuse(context, "expireMonth", ValidCard.CARD_EXPIRED);
        boolean year = card.expireYear() == null
                || CardRules.isYear(card.expireYear().reveal())
                || refuse(context, "expireYear", ValidCard.CARD_EXPIRED);
        boolean date = !month
                || !year
                || card.expireMonth() == null
                || card.expireYear() == null
                || !CardRules.isExpired(
                        card.expireMonth().reveal(), card.expireYear().reveal(), clock.instant())
                || refuse(context, "expireMonth", ValidCard.CARD_EXPIRED);
        boolean cvc = card.cvc() == null
                || CardRules.isCvc(card.cvc().reveal(), text(card.cardNumber()))
                || refuse(context, "cvc", ValidCard.CARD_CVC_INVALID);
        return number && month && year && date && cvc;
    }

    private static String text(SensitiveText text) {
        return text == null ? "" : text.reveal();
    }

    /** The template is the error code; ApiExceptionHandler reports it as errors[].code. Always false. */
    private static boolean refuse(ConstraintValidatorContext context, String field, String code) {
        context.buildConstraintViolationWithTemplate(code)
                .addPropertyNode(field)
                .addConstraintViolation();
        return false;
    }
}
