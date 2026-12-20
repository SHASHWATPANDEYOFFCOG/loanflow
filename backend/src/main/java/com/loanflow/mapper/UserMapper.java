package com.loanflow.mapper;

import com.loanflow.dto.ApplicantDto;
import com.loanflow.dto.UserDto;
import com.loanflow.dto.UserRefDto;
import com.loanflow.entity.User;
import org.mapstruct.Mapper;

@Mapper
public interface UserMapper {

    UserDto toDto(User user);

    ApplicantDto toApplicant(User user);

    UserRefDto toRef(User user);
}
