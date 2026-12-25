-- Nombres ficticios, más fáciles de seguir en el panel
update medico set nombre = 'Dra. Elena Campos' where id = '0f8fad5b-d9cb-469f-a165-70867728950e';
update medico set nombre = 'Dr. Mateo Rivas' where id = '7c9e6679-7425-40de-944b-e07fc1f90ae7';
insert into medico values
    ('3f2504e0-4f89-41d3-9a0c-0305e82c3301', 'Dra. Lucía Herrera', 'Cardiología'),
    ('9a1b7c52-6d1e-4c8a-8f0e-2b5d3a7e6f14', 'Dr. Andrés Molina', 'Traumatología'),
    ('c56a4180-65aa-42ec-a945-5fd21dec0538', 'Dra. Paula Ibáñez', 'Dermatología');
