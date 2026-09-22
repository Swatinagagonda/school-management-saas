package com.schoolmanagement.communication.dto;

import com.schoolmanagement.communication.DeliveryChannel;
import com.schoolmanagement.communication.DeliveryStatus;

import java.util.Map;

/**
 * What publishing a notice actually did.
 *
 * <p>Returns the fan-out result rather than a bare 200, because "published"
 * and "reached somebody" are different facts and a school needs to be able to
 * tell them apart. A notice to parents currently publishes successfully and
 * reaches nobody; saying so here is what stops that being discovered weeks
 * later.
 *
 * @param notice        the notice, now published
 * @param recipients    how many inboxes received a copy
 * @param channels      what each delivery channel did
 * @param deliveryNote  plain-language explanation, shown verbatim in the UI
 */
public record PublishNoticeResponse(
        NoticeResponse notice,
        int recipients,
        Map<DeliveryChannel, DeliveryStatus> channels,
        String deliveryNote
) {
}
