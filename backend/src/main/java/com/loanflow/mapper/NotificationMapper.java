package com.loanflow.mapper;

import com.loanflow.dto.DocumentDto;
import com.loanflow.dto.NotificationDto;
import com.loanflow.dto.RejectionReasonDto;
import com.loanflow.entity.Document;
import com.loanflow.entity.Notification;
import com.loanflow.entity.RejectionReason;
import org.mapstruct.Mapper;

@Mapper
public interface NotificationMapper {

    NotificationDto toDto(Notification notification);

    DocumentDto toDto(Document document);

    RejectionReasonDto toDto(RejectionReason reason);
}
